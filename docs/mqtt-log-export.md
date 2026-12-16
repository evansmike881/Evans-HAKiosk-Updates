# MQTT Log Export – HA automation examples

Evans-HAKiosk exports app logs (panel.log + panel.1–4.log, bounded 64 KB) as chunked MQTT messages with SHA-256 integrity. No `sha256` template filter is needed because the device publishes the hash directly.

## Entity names (replace `<device_id>` with your tablet's ID)

| Type | Entity / State topic | Purpose |
|------|---------------------|---------|
| button | `button.evans_<prefix>_export_logs` | Triggers async export (disabled by default) |
| sensor | `sensor.evans_<prefix>_log_export_status` | Status: `idle`, `exporting`, `complete`, `busy`, or error text |
| select | `select.evans_<prefix>_log_level` | Log level for future exports (`INFO`, `DEBUG`, `VERBOSE`) |

The state prefix is `evans_hakiosk/<device_id>`. The device identifier (HA registry) is `evans_<device_id>`. Discovery topics follow the pattern `homeassistant/<type>/evans_<device_id>/<unique_id>/config`.

## Method 1 – Listen to a topic (simplest)

Create an automation that listens for the `complete` message and downloads chunks:

```yaml
automation:
  - alias: "Kiosk log export receiver"
    trigger:
      - platform: mqtt
        topic: "evans_hakiosk/<device_id>/logs/dump/+/complete"
    action:
      - service: persistent_notification.create
        data:
          title: "Log export complete"
          message: >
            Export {{ trigger.payload_json.export_id[:8] }}
            ({{ trigger.payload_json.chunk_count }} chunks,
             SHA-256 {{ trigger.payload_json.sha256[:16] }}...)
```

To retrieve the full log text, subscribe to `evans_hakiosk/<device_id>/logs/dump/#` and collect messages in order:

1. The `config` message gives `total_chunks` and `sha256`.
2. Messages on `<prefix>/chunk/N` (N = 0, 1, …) carry JSON:
   ```json
   {"export_id": "...", "seq": 0, "lines": "log line content"}
   ```
3. The `complete` message confirms delivery with final SHA-256 and metadata:
   ```json
   {"export_id": "...", "total_bytes": 12345, "chunk_count": 10,
    "sha256": "abcdef...", "truncated": false, "timestamp": 1700000000000}
   ```

Reassemble by concatenating `lines` from each chunk in `seq` order. Verify the SHA-256 of the concatenated text against `sha256` in the `complete` message.

## Method 2 – Appending to a file on the HA host (persistent storage)

Requires `allowlist_external_dirs` in `configuration.yaml`:

```yaml
homeassistant:
  allowlist_external_dirs:
    - /config/kiosk_logs
```

### Step 1: shell_command for appending chunks

```yaml
shell_command:
  kiosk_append_chunk: >
    echo {{ lines }} >> /config/kiosk_logs/{{ export_id }}.part
```

> **Note:** `lines` is a JSON string field from the chunk payload. If it contains quotes or special characters, use `to_json` in the template:
> ```yaml
> kiosk_append_chunk: >
>   echo {{ lines | to_json }} >> /config/kiosk_logs/{{ export_id }}.part
> ```

### Step 2: Automation to collect chunks

```yaml
automation:
  - alias: "Kiosk chunk collector"
    trigger:
      - platform: mqtt
        topic: "evans_hakiosk/<device_id>/logs/dump/+/chunk/#"
    action:
      - service: shell_command.kiosk_append_chunk
        data:
          export_id: "{{ trigger.topic.split('/')[6] }}"
          lines: "{{ payload_json.lines }}"
```

### Step 3: Automation to assemble and verify on `complete`

```yaml
automation:
  - alias: "Kiosk log export complete"
    trigger:
      - platform: mqtt
        topic: "evans_hakiosk/<device_id>/logs/dump/+/complete"
    condition:
      - condition: template
        value_template: "{{ payload_json.truncated != true }}"
    action:
      - service: shell_command.kiosk_assemble_log
        data:
          export_id: "{{ trigger.payload_json.export_id }}"
      - service: persistent_notification.create
        data:
          title: "Kiosk log ready"
          message: >
            Export {{ trigger.payload_json.export_id[:8] }} saved to
            /config/kiosk_logs/{{ trigger.payload_json.export_id }}.txt
```

### Step 4: Assemble shell command (runs `sort` on the .part files)

```yaml
shell_command:
  kiosk_assemble_log: >
    sort -t/ -k3 -n /config/kiosk_logs/{{ export_id }}.part.* \
      > /config/kiosk_logs/{{ export_id }}.txt && \
    sha256sum /config/kiosk_logs/{{ export_id }}.txt
```

> **Caveat:** The chunk filenames must carry the sequence number for sorting. If `sort` is unavailable on the HA host, use a Python script instead:
> ```python
> import os, glob
> parts = sorted(glob.glob(f"/config/kiosk_logs/{export_id}.part.*"),
>                key=lambda p: int(p.rsplit('.', 1)[-1]))
> with open(f"/config/kiosk_logs/{export_id}.txt", "w") as out:
>     for p in parts:
>         with open(p) as f: out.write(f.read())
> ```

## VERBOSE mode – full stack traces and logcat

Set the `log_level` select to `VERBOSE` before exporting. In this mode:

- All `d()`/`v()` calls are recorded (MQTT connect/publish, kiosk policy actions, camera bind/unbind).
- Caught exceptions include their full Java stack trace in the log entry.
- The export includes a `[app logcat pid=<pid>]` header followed by the last 500 lines of the app's own logcat (`logcat -d --pid=<own_pid>`).

## Rate limiting

Exports are rate-limited to one per 60 seconds. If triggered again within that window, `log_export_status` is set to `busy`.

## Truncation

If the export exceeds 1000 chunks (250 KB), it is truncated. The `complete` message reports `"truncated": true`. The final SHA-256 covers only the truncated content.
