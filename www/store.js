/* Tidekeep's own storage: everything lives on this device first. Same doorway the app already uses, claude.use(name) */
(()=>{
const DBN='tidekeep',BASE='data/users/me/';
const open=new Promise((y,n)=>{const r=indexedDB.open(DBN,1);r.onupgradeneeded=()=>{const d=r.result;d.createObjectStore('docs',{keyPath:'p'});d.createObjectStore('files',{keyPath:'id'});d.createObjectStore('meta')};r.onsuccess=()=>y(r.result);r.onerror=()=>n(r.error);r.onblocked=()=>n(new Error('blocked'))});
const tx=async(st,mode,f)=>{const d=await open;return new Promise((y,n)=>{const t=d.transaction(st,mode),out=f(...[].concat(st).map(s=>t.objectStore(s)));t.oncomplete=()=>y(out&&'result'in out?out.result:undefined);t.onerror=t.onabort=()=>n(t.error||new Error('Storage stopped'))})};
const D=new Map;/* path -> {p,d,t,s}: d null means deleted, t when it changed, s 1 while it waits to sync */
let clock=0;const stamp=()=>clock=Math.max(Date.now(),clock+1);
const ready=(async()=>{for(const r of await tx('docs','readonly',s=>s.getAll())){D.set(r.p,r);clock=Math.max(clock,r.t)}})();
const bc='BroadcastChannel'in self?new BroadcastChannel('tidekeep'):null,subs=new Set,changed=new Set;let tick=0;
const clone=v=>v===undefined?undefined:JSON.parse(JSON.stringify(v)),colOf=p=>p.slice(0,p.lastIndexOf('/')),idOf=p=>p.slice(p.lastIndexOf('/')+1);
const snap=p=>{const r=D.get(p),x=!!r&&r.d!=null;return{id:idOf(p),exists:x,data:()=>x?clone(r.d):undefined,metadata:{fromCache:false,hasPendingWrites:false}}};
const run=q=>{let a=[...D.values()].filter(r=>r.d!=null&&colOf(r.p)==q.c);for(const[f,o,v]of q.w)a=a.filter(({d})=>{const x=d[f];return o=='=='?x===v:o=='!='?x!==v:o=='in'?v.includes(x):o=='array-contains'?Array.isArray(x)&&x.includes(v):x==null?false:o=='<'?x<v:o=='<='?x<=v:o=='>'?x>v:x>=v});
 const by=(x,y)=>x<y?-1:x>y?1:0;a.sort((x,y)=>by(x.p,y.p));if(q.o){const[f,dir]=q.o;a.sort((x,y)=>(x.d[f]==null)-(y.d[f]==null)||by(x.d[f],y.d[f])*(dir=='desc'?-1:1))}if(q.n)a=a.slice(0,q.n);const docs=a.map(r=>snap(r.p));return{docs,size:docs.length,empty:!docs.length,docChanges:()=>docs.map((doc,i)=>({type:'added',doc,oldIndex:-1,newIndex:i})),metadata:{fromCache:false,hasPendingWrites:false}}};
const tell=()=>{if(tick)return;tick=setTimeout(()=>{tick=0;const c=new Set(changed);changed.clear();for(const s of[...subs])if([...c].some(p=>s.p?p==s.p:colOf(p)==s.c))try{s.f()}catch(e){console.error(e)}},0)};
const watch=(k,f)=>{const s={...k,f};subs.add(s);ready.then(()=>setTimeout(()=>subs.has(s)&&f(),0));return()=>subs.delete(s)};
/* write rows that already have their time. Used by the app, by sync and by a restored backup */
const put=async(rows,quiet)=>{for(const r of rows){D.set(r.p,r);clock=Math.max(clock,r.t);changed.add(r.p)}tell();await tx('docs','readwrite',s=>{for(const r of rows)s.put(r)});bc?.postMessage(rows.map(r=>r.p));if(!quiet)TK.onlocal?.()};
if(bc)bc.onmessage=async e=>{if(!Array.isArray(e.data))return;for(const p of e.data){const r=await tx('docs','readonly',s=>s.get(p));if(r){D.set(p,r);clock=Math.max(clock,r.t);changed.add(p)}}tell()};
const merge=(a,b)=>{const o={...a};for(const k in b)o[k]=b[k]&&typeof b[k]=='object'&&!Array.isArray(b[k])&&o[k]&&typeof o[k]=='object'&&!Array.isArray(o[k])?merge(o[k],b[k]):b[k];return o};
const doc=p=>({id:idOf(p),path:p,get:async()=>(await ready,snap(p)),
 set:async d=>{await ready;const c=clone(d);await put([{p,d:c,t:stamp(),s:1}])},
 update:async d=>{await ready;const r=D.get(p);if(!r||r.d==null)throw{code:'invalid_argument',message:'Nothing here to update'};await put([{p,d:merge(r.d,clone(d)),t:stamp(),s:1}])},
 delete:async()=>{await ready;const r=D.get(p);if(r&&r.d!=null)await put([{p,d:null,t:stamp(),s:1}])},
 acquire:async()=>({acquired:true}),collection:c=>col(p+'/'+c),onSnapshot:f=>watch({p},()=>f(snap(p)))});
const query=q=>({where:(...w)=>query({...q,w:[...q.w,w]}),orderBy:(f,d='asc')=>query({...q,o:[f,d]}),limit:n=>query({...q,n}),get:async()=>(await ready,run(q)),onSnapshot:f=>watch({c:q.c},()=>f(run(q)))});
const newId=()=>[...crypto.getRandomValues(new Uint8Array(12))].map(b=>(b%36).toString(36)).join('')+Date.now().toString(36);
const col=c=>({...query({c,w:[]}),path:c,doc:id=>doc(c+'/'+(id||newId())),add:async d=>{const r=doc(c+'/'+newId());await r.set(d);return r}});
/* photos */
const assets={upload:async blob=>{const id='p'+newId();await tx('files','readwrite',s=>s.put({id,blob,t:stamp(),s:1}));TK.onlocal?.();return{id,url:'_blob/'+id}},delete:async id=>{await tx('files','readwrite',s=>s.put({id,blob:null,t:stamp(),s:1}));TK.onlocal?.()}};
const user={id:async()=>'me',isOwner:async()=>true,can:async()=>true,canEdit:async()=>true,profiles:async()=>({}),profile:async()=>null};
/* reminders while the app is open. The Android app sends its own */
const desktop=!window.TidekeepApp&&'Notification'in window&&'serviceWorker'in navigator?{notification:{show:async({body})=>(await navigator.serviceWorker.ready).showNotification('Tidekeep',{body,icon:'icon-192.png'})},permissions:{state:async()=>({granted:'granted',denied:'denied'})[Notification.permission]||'prompt'}}:null;
const NS={db:{doc,collection:col},user,assets,desktop};
window.claude={use:async n=>{await ready;return NS[n]||null}};
const b64=b=>new Promise((y,n)=>{const r=new FileReader;r.onload=()=>y(r.result);r.onerror=()=>n(r.error);r.readAsDataURL(b)}),unb=u=>{const[h,d]=u.split(','),s=atob(d),a=new Uint8Array(s.length);for(let i=0;i<s.length;i++)a[i]=s.charCodeAt(i);return new Blob([a],{type:h.slice(5).split(';')[0]})};
window.TK={ready,D,put,tx,stamp,b64,unb,BASE,files:()=>tx('files','readonly',s=>s.getAll()),meta:{get:k=>tx('meta','readonly',s=>s.get(k)),set:(k,v)=>tx('meta','readwrite',s=>s.put(v,k))},
 waiting:async()=>[...D.values()].filter(r=>r.s).length+(await TK.files()).filter(f=>f.s).length,
 /* one file with everything in it */
 backup:async()=>{await ready;return new Blob([JSON.stringify({tidekeep:1,at:Date.now(),docs:[...D.values()].filter(r=>r.d!=null).map(r=>({p:r.p,d:r.d,t:r.t})),files:await Promise.all((await TK.files()).filter(f=>f.blob).map(async f=>({id:f.id,t:f.t,u:await b64(f.blob)})))})],{type:'application/json'})},
 /* a backup replaces what is here: whatever it doesn't hold is removed */
 restore:async text=>{const o=JSON.parse(text);if(o?.tidekeep!=1||!Array.isArray(o.docs)||!o.docs.every(r=>typeof r?.p=='string'&&/^[\w\-.~:@+/]+$/.test(r.p)&&r.p.split('/').length%2==0&&r.d&&typeof r.d=='object'&&!Array.isArray(r.d)))throw new Error('not a Tidekeep backup');const have=new Set,rows=[];for(const r of o.docs){const p=r.p.replace(/^data\/users\/[^/]+\//,BASE);have.add(p);rows.push({p,d:r.d,t:stamp(),s:1})}for(const r of D.values())if(r.d!=null&&!have.has(r.p))rows.push({p:r.p,d:null,t:stamp(),s:1});
  const fs=(o.files||[]).filter(f=>/^[\w-]+$/.test(f?.id||'')&&/^data:image\/(png|jpeg|webp|gif);base64,/.test(f.u||''));await tx('files','readwrite',s=>{for(const f of fs)s.put({id:f.id,blob:unb(f.u),t:stamp(),s:1})});await put(rows);return{docs:o.docs.length,files:fs.length}}};
navigator.storage?.persist?.().catch(()=>{});
})();
