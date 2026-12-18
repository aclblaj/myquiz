const fs=require('fs'),path=require('path'),http=require('http'),{spawn}=require('child_process');
const root=process.argv[2] || path.resolve(__dirname,'../../../../..'),preview=path.join(root,'myquiz-thymeleaf/target/ui-preview'),assets=path.join(root,'myquiz-thymeleaf/src/main/resources/static');
const output=path.join(root,'target/ui-browser');fs.mkdirSync(output,{recursive:true});
const pause=ms=>new Promise(r=>setTimeout(r,ms));
const server=http.createServer((req,res)=>{
 const url=new URL(req.url,'http://127.0.0.1'),name=decodeURIComponent(url.pathname);
 const staticAsset=/^\/(css|js|images)\//.test(name);
 const file=staticAsset?path.join(assets,name):path.join(preview,path.basename(name));
 if(!(file.startsWith(assets)||file.startsWith(preview))||!fs.existsSync(file)||fs.statSync(file).isDirectory()){res.writeHead(503,{'Content-Type':'application/json'});res.end('{"code":"SERVICE_UNAVAILABLE","message":"Synthetic preview: external services disabled"}');return;}
 const ext=path.extname(file);res.writeHead(200,{'Content-Type':({'.html':'text/html; charset=utf-8','.css':'text/css','.js':'text/javascript','.png':'image/png','.svg':'image/svg+xml'})[ext]||'application/octet-stream'});res.end(fs.readFileSync(file));
});
let browser,ws;const results=[];
(async()=>{
 await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
 const origin=`http://127.0.0.1:${server.address().port}`;
 const candidates=[process.env.MYQUIZ_BROWSER_BIN,'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe','C:/Program Files/Google/Chrome/Application/chrome.exe','/usr/bin/chromium','/usr/bin/google-chrome'].filter(Boolean);
 const executable=candidates.find(x=>fs.existsSync(x));if(!executable)throw Error('No local Chromium browser');
 const profile=path.join(output,'profile-'+Date.now());
 browser=spawn(executable,['--headless=new','--disable-gpu','--no-first-run','--no-default-browser-check','--remote-debugging-port=0','--user-data-dir='+profile,'about:blank'],{windowsHide:true,stdio:'ignore'});
 let debugFile=path.join(profile,'DevToolsActivePort');for(let i=0;i<100&&!fs.existsSync(debugFile);i++)await pause(100);
 if(!fs.existsSync(debugFile))throw Error('Browser debugging port unavailable');
 const port=fs.readFileSync(debugFile,'utf8').split('\n')[0];
 const targets=await(await fetch(`http://127.0.0.1:${port}/json/list`)).json();
 ws=new WebSocket(targets.find(x=>x.type==='page').webSocketDebuggerUrl);
 await new Promise((resolve,reject)=>{ws.onopen=resolve;ws.onerror=reject;});
 let nextId=1;const pending=new Map();let loadWait;
 ws.onmessage=event=>{const m=JSON.parse(event.data);if(m.id){const p=pending.get(m.id);if(p){pending.delete(m.id);m.error?p.reject(Error(JSON.stringify(m.error))):p.resolve(m.result);}}else if(m.method==='Page.loadEventFired')loadWait?.();};
 const command=(method,params={})=>new Promise((resolve,reject)=>{const id=nextId++;pending.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}));});
 const evaluate=async expression=>{const r=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(r.exceptionDetails)throw Error(r.exceptionDetails.text+' '+r.exceptionDetails.exception?.description);return r.result.value;};
 async function navigate(file){const loaded=new Promise((resolve,reject)=>{const t=setTimeout(()=>reject(Error('Navigation timeout '+file)),15000);loadWait=()=>{clearTimeout(t);resolve();};});await command('Page.navigate',{url:origin+'/'+file});await loaded;await pause(80);}
 await command('Page.enable');await command('Runtime.enable');await command('Network.enable');
 await command('Network.setBlockedURLs',{urls:['http://localhost:*/*','http://localhost/*','https://*/*','http://host.docker.internal/*']});
 const files=fs.readdirSync(preview).filter(f=>f.endsWith('.html'));
 for(const width of [320,768,1440]){
  await command('Emulation.setDeviceMetricsOverride',{width,height:1000,deviceScaleFactor:1,mobile:false});
  for(const file of files){
   await navigate(file);
   const geometry=await evaluate(`({width:innerWidth,scroll:document.documentElement.scrollWidth,headings:document.querySelectorAll('h1').length,main:!!document.querySelector('main'),missingLabels:[...document.querySelectorAll('input:not([type=hidden]):not([type=checkbox]),select,textarea')].filter(e=>!e.labels?.length&&!e.getAttribute('aria-label')&&!e.getAttribute('aria-labelledby')).map(e=>e.id||e.name).filter(Boolean)})`);
   results.push({file,width,...geometry,pass:geometry.scroll<=width+1&&geometry.headings===1&&geometry.main&&geometry.missingLabels.length===0});
   if(width===1440&&['course-list.html','question-editor-mc.html','question-editor-tf.html','duplicate-recompute.html'].includes(file)||width===320&&file==='question-editor-mc.html'){
    const screenshot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});fs.writeFileSync(path.join(output,file.replace('.html','')+'-'+width+'.png'),Buffer.from(screenshot.data,'base64'));
   }
  }
 }
 await navigate('question-editor-tf.html');
 const sample=await evaluate(`(async()=>{const form=document.getElementById('question-editor-form');const before=JSON.stringify([...new FormData(form)]);window.confirm=()=>true;window.fetch=async()=>{throw Error('Synthetic failure')};document.querySelector('[data-editor-sample]').click();await new Promise(r=>setTimeout(r,50));return {unchanged:before===JSON.stringify([...new FormData(form)]),feedback:document.getElementById('editor-feedback').textContent}})()`);
 results.push({scenario:'failed TF sample keeps all fields',pass:sample.unchanged,...sample});
 await navigate('duplicate-recompute.html');
 const cascade=await evaluate(`(async()=>{
  const form=document.getElementById('duplicateForm'),course=document.getElementById('courseSelect'),bank=document.getElementById('questionBankSelect');
  window.__options=[];window.fetch=()=>new Promise(resolve=>__options.push(resolve));
  course.add(new Option('Other course','8'));course.value='8';course.dispatchEvent(new Event('change',{bubbles:true}));
  const blocked=[...form.querySelectorAll('button[name=action]:not([value=loadCascade])')].every(b=>b.disabled);
  course.value='7';course.dispatchEvent(new Event('change',{bubbles:true}));
  __options[0]({ok:true,json:async()=>({questionBanks:[{id:800,name:'Stale bank'}],authors:[]})});await new Promise(r=>setTimeout(r,10));
  const staleIgnored=![...bank.options].some(o=>o.value==='800');
  __options[1]({ok:true,json:async()=>({questionBanks:[{id:34,name:'Current bank'}],authors:[]})});await new Promise(r=>setTimeout(r,10));
  const currentLoaded=[...bank.options].some(o=>o.value==='34')&&!form.querySelector('[value=recompute]').disabled;
  course.value='8';course.dispatchEvent(new Event('change',{bubbles:true}));__options[2]({ok:false});await new Promise(r=>setTimeout(r,10));
  const failureBlocked=form.querySelector('[value=recompute]').disabled&&!document.getElementById('refreshCriteria').hidden;
  return {blocked,staleIgnored,currentLoaded,failureBlocked};
 })()`);
 results.push({scenario:'dependent choices do not broaden scope on loading, stale response or failure',...cascade,pass:Object.values(cascade).every(Boolean)});
 for(const file of ['question-editor-mc.html','question-editor-tf.html','course-list.html']){
  await navigate(file);const zoom=await evaluate(`(()=>{document.documentElement.style.zoom='2';return {width:innerWidth,scroll:document.documentElement.scrollWidth};})()`);
  results.push({scenario:'200 percent CSS zoom',file,...zoom,pass:zoom.scroll<=zoom.width+1});
 }
 await navigate('course-list.html');
 await evaluate(`(()=>{const d=document.querySelector('details.ui-actions-menu');d.open=true;d.querySelector('summary').focus();})()`);
 await command('Input.dispatchKeyEvent',{type:'keyDown',key:'Escape',code:'Escape'});
 results.push({scenario:'Escape closes focused action disclosure',pass:await evaluate(`!document.querySelector('details.ui-actions-menu').open`)});
 await command('Emulation.setScriptExecutionDisabled',{value:true});
 for(const file of ['course-list.html','question-editor-mc.html','question-editor-tf.html','duplicate-recompute.html']){
  await navigate(file);
  const state=await evaluate(`({forms:document.forms.length,save:!!document.querySelector('button[type=submit]:not([disabled])'),refreshVisible:document.getElementById('refreshCriteria')?getComputedStyle(document.getElementById('refreshCriteria')).display!=='none':true,navigation:document.querySelectorAll('details.main-menu-item').length})`);
  results.push({scenario:'no JavaScript',file,...state,pass:state.save&&state.refreshVisible&&state.navigation>0});
 }
 const report={pages:files.length,checks:results.length,failed:results.filter(r=>!r.pass),results};fs.writeFileSync(path.join(output,'report.json'),JSON.stringify(report,null,2));
 console.log(JSON.stringify({pages:report.pages,checks:report.checks,failed:report.failed},null,2));if(report.failed.length)process.exitCode=1;
})().catch(error=>{console.error(error.stack);process.exitCode=1;}).finally(()=>{ws?.close();browser?.kill();server.close();});
