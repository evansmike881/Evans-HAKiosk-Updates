(function () {
  'use strict';
  window.evansKioskInstall = function (options) {
    if (location.origin !== options.origin) return;
    var previous = window.__evansKiosk;
    if (previous && previous.token === options.token && previous.root === options.root) {
      previous.refresh(); previous.reportPath(); return;
    }
    if (previous) previous.cleanup();
    var state = { token: options.token, root: options.root, disposed: false, conn: null, fetching: false, again: false, failed: false, retryTimer: null };
    var bridge = window.EvansKioskBridge;
    var unsubscriber = null;
    var oldPush = history.pushState;
    var oldReplace = history.replaceState;
    var reportPath = function () {
      if (!state.disposed && location.origin === options.origin) bridge.pathChanged(options.token, location.pathname);
    };
    var push = function () { var result = oldPush.apply(history, arguments); reportPath(); return result; };
    var replace = function () { var result = oldReplace.apply(history, arguments); reportPath(); return result; };
    history.pushState = push;
    history.replaceState = replace;
    window.addEventListener('popstate', reportPath);
    window.addEventListener('hashchange', reportPath);
    window.addEventListener('location-changed', reportPath);
    var ready = function () { state.refresh(); };
    var scheduleRetry = function (attempt) {
      if (state.disposed) return;
      if (state.retryTimer) { clearTimeout(state.retryTimer); state.retryTimer = null; }
      var delays = [1000, 2000, 5000, 15000, 30000];
      var delay = attempt < delays.length ? delays[attempt] : 60000;
      state.retryTimer = setTimeout(function () {
        state.retryTimer = null;
        if (!state.disposed) state.refresh();
      }, delay);
    };
    state.refresh = async function () {
      if (state.disposed) return;
      if (state.fetching) { state.again = true; return; }
      state.fetching = true;
      try {
        var connection = await window.hassConnection;
        var conn = connection && connection.conn;
        if (!conn) throw new Error('HA connection not ready');
        if (state.disposed) return;
        if (state.conn !== conn) {
          if (unsubscriber) { unsubscriber(); unsubscriber = null; }
          if (state.conn && state.conn.removeEventListener) state.conn.removeEventListener('ready', ready);
          state.conn = conn;
          if (conn.addEventListener) conn.addEventListener('ready', ready);
        }
        if (!unsubscriber) {
          var unsubscribe = await conn.subscribeEvents(function (event) {
            if (!event.data || event.data.url_path === options.urlPath) state.refresh();
          }, 'lovelace_updated');
          if (state.disposed || state.conn !== conn) { unsubscribe(); return; }
          unsubscriber = unsubscribe;
        }
        var config = await conn.sendMessagePromise({ type: 'lovelace/config', url_path: options.urlPath });
        if (!config || !Array.isArray(config.views)) throw new Error('No view metadata');
        if (!state.disposed) {
          var metadata = { views: config.views.map(function (view) {
            return { title: view.title || '', path: view.path || '', subview: view.subview === true };
          }) };
          if (state.failed) {
            state.failed = false;
            state.retryCount = 0;
            bridge.viewsRecovered(options.token);
          }
          if (state.retryTimer) { clearTimeout(state.retryTimer); state.retryTimer = null; }
          bridge.viewsReceived(options.token, JSON.stringify(metadata));
          reportPath();
        }
      } catch (_) {
        if (!state.disposed) {
          state.failed = true;
          bridge.fetchFailed(options.token);
          scheduleRetry(state.again ? 0 : (state.retryCount || 0));
          state.again = false;
          state.retryCount = (state.retryCount || 0) + 1;
        }
      } finally {
        state.fetching = false;
        if (state.again && !state.disposed) { state.again = false; Promise.resolve().then(state.refresh); }
      }
    };
    state.reportPath = reportPath;
    state.navigate = function (target) {
      if (state.disposed || location.origin !== options.origin) return false;
      var current = location.pathname;
      var url = new URL(target, location.origin);
      var inDashboard = function (path) { return path === options.root || path.indexOf(options.root + '/') === 0; };
      if (url.origin !== options.origin || !inDashboard(current) || !inDashboard(url.pathname)) return false;
      history.pushState(null, '', url.pathname + url.search + url.hash);
      window.dispatchEvent(new Event('location-changed'));
      reportPath();
      return true;
    };
    state.cleanup = function () {
      state.disposed = true;
      if (state.retryTimer) { clearTimeout(state.retryTimer); state.retryTimer = null; }
      if (unsubscriber) unsubscriber();
      if (state.conn && state.conn.removeEventListener) state.conn.removeEventListener('ready', ready);
      if (history.pushState === push) history.pushState = oldPush;
      if (history.replaceState === replace) history.replaceState = oldReplace;
      window.removeEventListener('popstate', reportPath);
      window.removeEventListener('hashchange', reportPath);
      window.removeEventListener('location-changed', reportPath);
    };
    window.__evansKiosk = state;
    reportPath(); state.refresh();
    if (!window.hassConnection && window.customElements) {
      customElements.whenDefined('home-assistant').then(function () { if (!state.disposed) state.refresh(); });
    }
  };
})();
