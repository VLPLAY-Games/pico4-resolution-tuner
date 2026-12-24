const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const path = require('node:path');
const html = fs.readFileSync(path.join(__dirname,'../assets/index.html'),'utf8');
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1];
class Element {
 constructor(){this.children=[];this.value='';this.checked=false;this.hidden=false;this.disabled=false;this.className='';this._text='';}
 append(v){this.children.push(v);}
 set textContent(v){this._text=v;this.children=[];}
 get textContent(){return this._text;}
}
const elements = new Map();
const get=id=>{if(!elements.has(id))elements.set(id,new Element());return elements.get(id);};
get('resolution').value='1920';
const profiles=JSON.parse(fs.readFileSync(path.join(__dirname,'../assets/defaults.json'),'utf8'));
const apps=Object.keys(profiles).map((p,i)=>({package:p,name:['Beat Saber','Walkabout','Budget Cuts','FNaF','Moss','Moss II'][i],system:false}));
const state={profiles,original:{width:'1920',height:'1920'}};
const calls=[];
const context = vm.createContext({
 document:{getElementById:get,querySelectorAll:()=>[],createElement:()=>new Element()},
 PicoNative:{call:s=>{const req=JSON.parse(s);calls.push(req);if(req.action==='measure')return JSON.stringify({ok:true,measurement:{available:true,width:2304,height:2304,time:'12-24 20:56:45.372'}});if(req.action==='save')state.profiles[req.package]=req.resolution;return JSON.stringify({ok:true,state,apps,device:'Test PICO',current:['1920','1920','90','90.000000']});}},
 setTimeout,confirm:()=>true,console
});
const wait=()=>new Promise(r=>setTimeout(r,160));
(async()=>{
 vm.runInContext(script,context);await wait();
 assert.equal(get('count').textContent,'6 приложений');
 assert.equal(get('title').textContent,'Beat Saber');
 assert.equal(get('resolution').value,1920);
 vm.runInContext("select('com.polyarc.MossGame')",context);
 assert.equal(get('resolution').value,1680);
 get('resolution').value='1700';vm.runInContext('save()',context);await wait();
 assert.equal(state.profiles['com.polyarc.MossGame'],1700);
 state.profiles['com.polyarc.MossGame']=1680;vm.runInContext('refresh()',context);await wait();
 assert.equal(get('resolution').value,1680);
 get('resolution').value='9999';const before=calls.length;vm.runInContext('save()',context);await wait();
 assert.equal(calls.length,before);assert.match(get('message').textContent,/1024/);
 get('resolution').value='1650';vm.runInContext('launch()',context);await wait();
 const launch=calls.find(c=>c.action==='launch');assert.equal(launch.resolution,1650);assert.equal(launch.package,'com.polyarc.MossGame');
 get('search').value='Moss';vm.runInContext('render()',context);assert.equal(get('count').textContent,'2 приложений');
 vm.runInContext('measure()',context);await wait();assert.match(get('measurement').textContent,/2304 × 2304/);
 console.log('UI behavior: PASS (six presets, exact Moss values, save, external refresh, invalid size blocked, launch, search)');
})().catch(e=>{console.error(e);process.exitCode=1;});
