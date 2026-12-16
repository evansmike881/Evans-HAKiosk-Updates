# MQTT Log Export

Export full verbose logs from Evans-HAKiosk to Home Assistant via MQTT discovery.

## Discovered Entities

| Type | Name | Key | Description |
|------|------|-----|-------------|
| `button` | Export logs | `export_logs` | Triggers a log export session |
| `sensor` | Log export status | `log_export_status` | Status: `idle`, `exporting`, `rate_limited` |
| `text` | Log chunk (publish sequentially) | `log_export_chunk` | Receives chunks during export (optimistic) |
| `sensor` | Log export total chunks | `log_export_total_chunks` | Total number of chunks in current export |
| `sensor` | Log export last hash | `log_export_last_hash` | SHA-256 hash of exported log content for verification |

## How It Works

1. Press the **Export logs** button in Home Assistant (or publish to `<state_prefix>/export_logs/set`)
2. The app:
   - Checks rate limit (60s minimum between exports)
   - Reads up to 500 lines (~64KB) of recent logs from internal storage
   - Redacts the MQTT password from all log content
   - Computes SHA-256 hash of the redacted content
   - Splits into 250-character chunks
   - Publishes each chunk to `<state_prefix>/log_export_chunk` with 500ms delay between chunks
3. Status updates publish to `<state_prefix>/log_export_status`
4. After export completes, `log_export_status` returns to `idle`

## Security

- **Password redaction**: The MQTT password is redacted from all exported content using two methods:
  - Exact string replacement (passwords >= 4 characters)
  - Regex pattern for `"mqttPassword":"value"` fields
- **Rate limiting**: Maximum one export per 60 seconds to prevent DoS
- **Chunk size limit**: Maximum 1000 chunks per export (~250KB)
- **No credentials in logs**: The SHA-256 hash allows verification without exposing content

## Home Assistant Automation Example

```yaml
# Notify when log export completes
automation:
  - alias: "Log export complete notification"
    trigger:
      - platform: state
        entity_id: sensor.evans_hakiosk_log_export_status
        to: "idle"
    condition:
      - condition: template
        value_template: "{{ trigger.from_state.state == 'exporting' }}"
    action:
      - service: notify.mobile_app_your_phone
        data:
          title: "Log Export Complete"
          message: "SHA-256: {{ states('sensor.evans_hakiosk_log_export_last_hash')[:16] }}..."

# Retrieve exported logs via MQTT (alternative to HA UI)
mqtt:
  - topic: "evans_hakiosk/<device_id>/log_export_chunk"
    payload_received: |
      {% set chunk = trigger.payload %}
      {{ chunk }}
```

## Retrieving Logs

### Via Home Assistant
1. Press the **Export logs** button
2. Wait for `log_export_status` to change from `exporting` to `idle`
3. Check `log_export_last_hash` for verification
4. Use MQTT subscriber or the `log_export_chunk` text entity state history

### Via MQTT Directly
```bash
# Subscribe to all log chunks
mosquitto_sub -h <broker> -t "evans_hakiosk/<device_id>/log_export_chunk"

# Trigger export
mosquitto_pub -h <broker> -t "evans_hakiosk/<device_id>/export_logs/set" -m ""
```

### Reassembling Chunks
Chunks are published sequentially with 500ms delays. To reassemble:
```python
chunks = []  # Collect from MQTT topic
full_log = "".join(chunks)
# Verify hash
import hashlib
expected_hash = "..."  # From log_export_last_hash sensor
actual_hash = hashlib.sha256(full_log.encode()).hexdigest()
assert actual_hash == expected_hash
```

## Troubleshooting

- **Status stays `exporting`**: The export timed out after 60s. Check network connectivity.
- **Status is `rate_limited`**: Wait 60 seconds and try again.
- **Status is `idle` but no chunks received**: The log content was empty or too small to produce chunks.
