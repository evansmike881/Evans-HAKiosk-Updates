// Run with Node.js: node tests/dashboard-bridge.test.mjs
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath,pathToFileURL} from 'node:url';
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const source = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/dashboard-bridge.js'), 'utf8');

function fixture() {
  const pageEvents = new Map(), readyEvents = new Map();
  const metadata = [], paths = [], requests = [];
  const subscriptions = []; let unsubscribeCount = 0, failures = 0, pushes = 0;
  let config = {views:[{title:'Home',path:'home'},{title:'Kitchen',path:'kitchen'},{title:'Hidden',subview:true}]};
  let reject = false, rejectSubscription = false;
  const location = new URL('http://ha.local:8123/wall-tablet/home?hide_sidebar');
  const conn = {
    addEventListener(type, callback) { readyEvents.set(type, callback); },
    removeEventListener(type) { readyEvents.delete(type); },
    async subscribeEvents(callback, type) {
      if (rejectSubscription) throw new Error('offline subscription');
      subscriptions.push({callback,type}); return () => { unsubscribeCount++; };
    },
    async sendMessagePromise(request) { requests.push(request); if (reject) throw new Error('offline'); return config; }
  };
  const history = {
    pushState(_state, _title, target) { pushes++; location.href = new URL(target, location.origin).href; },
    replaceState(_state, _title, target) { location.href = new URL(target, location.origin).href; }
  };
  const window = {
    hassConnection:Promise.resolve({conn}), history, location,
    EvansKioskBridge:{viewsReceived(token,json){metadata.push({token,json:JSON.parse(json)});},pathChanged(token,value){paths.push(value);},fetchFailed(){failures++;}},
    addEventListener(type,callback){pageEvents.set(type,callback);}, removeEventListener(type){pageEvents.delete(type);},
    dispatchEvent(event){const listener=pageEvents.get(event.type);if(listener)listener(event);}
  };
  const context = {window,location,history,URL,Event:class {constructor(type){this.type=type;}},Promise};
  vm.runInNewContext(source,context);
  const options = {token:'nonce-1',origin:location.origin,root:'/wall-tablet',urlPath:'wall-tablet'};
  return {window,history,location,metadata,paths,requests,subscriptions,pageEvents,readyEvents,options,
    setConfig(value){config=value;},reject(value){reject=value;},rejectSubscription(value){rejectSubscription=value;},
    stats(){return {unsubscribeCount,failures,pushes};}};
}
const settle = async () => { for (let n=0;n<20;n++) await Promise.resolve(); };
async function run() {
  let count = 0;
  {
    const f=fixture(); f.window.evansKioskInstall(f.options); await settle();
    assert.equal(f.subscriptions.length,1); assert.equal(f.subscriptions[0].type,'lovelace_updated');
    assert.equal(f.requests[0].type,'lovelace/config');assert.equal(f.requests[0].url_path,'wall-tablet');
    assert.equal(f.metadata[0].json.views[1].title,'Kitchen');assert.equal(f.paths.at(-1),'/wall-tablet/home');
    assert.equal(f.window.__evansKiosk.navigate('http://ha.local:8123/wall-tablet/kitchen?hide_sidebar'),true);
    assert.equal(f.location.search,'?hide_sidebar'); assert.equal(f.paths.at(-1),'/wall-tablet/kitchen');
    assert.equal(f.stats().pushes,1);assert.equal(f.requests.length,1); // SPA navigation neither fetches config nor reloads.
    f.history.replaceState(null,'','/wall-tablet/home?hide_sidebar');assert.equal(f.paths.at(-1),'/wall-tablet/home');
    f.window.evansKioskInstall(f.options);await settle();assert.equal(f.subscriptions.length,1);
    f.setConfig({views:[{title:'New home',path:'home'}]});
    f.subscriptions[0].callback({data:{url_path:'other-dashboard'}});await settle();assert.equal(f.metadata.length,2);
    f.subscriptions[0].callback({data:{url_path:'wall-tablet'}});await settle();assert.equal(f.metadata.at(-1).json.views[0].title,'New home');
    f.readyEvents.get('ready')();await settle();assert.equal(f.subscriptions.length,1);
    assert.equal(f.window.__evansKiosk.navigate('https://other.local/wall-tablet/home'),false);
    assert.equal(f.window.__evansKiosk.navigate('/other-dashboard/home'),false); count++;
  }
  {
    const f=fixture();f.window.evansKioskInstall(f.options);await settle();
    const previous=f.metadata.length;f.reject(true);f.window.__evansKiosk.refresh();await settle();
    assert.equal(f.metadata.length,previous);assert.equal(f.stats().failures,1);
    f.reject(false);f.window.__evansKiosk.refresh();await settle();assert.equal(f.metadata.length,previous+1);count++;
  }
  {
    const f=fixture();f.rejectSubscription(true);f.window.evansKioskInstall(f.options);await settle();assert.equal(f.stats().failures,1);
    f.rejectSubscription(false);f.window.__evansKiosk.refresh();await settle();assert.equal(f.subscriptions.length,1);assert.equal(f.metadata.length,1);count++;
  }
  {
    const f=fixture();f.window.evansKioskInstall(f.options);await settle();
    f.window.evansKioskInstall({...f.options,token:'nonce-2'});await settle();
    assert.equal(f.stats().unsubscribeCount,1);assert.equal(f.subscriptions.length,2);
    assert.equal(f.metadata.at(-1).token,'nonce-2');f.window.__evansKiosk.cleanup();assert.equal(f.pageEvents.size,0);count++;
  }
  {
    const f=fixture();f.window.evansKioskInstall({...f.options,origin:'https://foreign.local'});await settle();
    assert.equal(f.requests.length,0);assert.equal(f.metadata.length,0);count++;
  }
  return `${count} dashboard JavaScript integration scenarios passed`;
}
export default run;
if(typeof process !== 'undefined' && process.argv?.[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href)
  run().then(console.log).catch(error=>{console.error(error);process.exitCode=1;});
