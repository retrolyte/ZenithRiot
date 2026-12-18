/* controllers come from the app itself, in the same shape the browser would give */
if(window.ZRNative){let at=-1,raw='',list=[null,null,null,null];
const read=()=>{const n=performance.now();if(n-at<4)return list;at=n;const s=ZRNative.pads();if(s===raw)return list;raw=s;list=[null,null,null,null];
 for(const l of s.split('\n')){if(!l)continue;const q=l.split('\t'),i=+q[0],v=q.slice(2).map(Number);
  list[i]={index:i,id:q[1],connected:true,mapping:'standard',timestamp:n,axes:v.slice(0,4).map(x=>x/1000),buttons:v.slice(4).map(x=>({value:x/100,pressed:x>50,touched:x>0})),vibrationActuator:{playEffect:(_,o)=>{ZRNative.rumble(i,Math.round(Math.max(o.strongMagnitude||0,o.weakMagnitude||0)*255),o.duration|0);return Promise.resolve('complete')}}}}
 return list};
Object.defineProperty(navigator,'getGamepads',{value:read,configurable:true});
Object.defineProperty(navigator,'clipboard',{value:{writeText:async t=>ZRNative.copy(t)},configurable:true});
window.zrBack=()=>{const h=i=>document.getElementById(i).hidden;if(!document.getElementById('load')&&!h('title')&&h('pop'))ZRNative.exit();else dispatchEvent(new KeyboardEvent('keydown',{code:'Escape',key:'Escape',bubbles:true}))}}
