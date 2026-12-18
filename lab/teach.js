const $ = id => document.getElementById(id)
const KEY='mote.motion.v1'
const fresh=()=>new swimmer.Swim(0,new Float32Array(64))
function resume(){
  try {
    const item=JSON.parse(localStorage.getItem(KEY))
    if(item && Number.isInteger(item.n) && item.w?.length===64)
      return new swimmer.Swim(item.n,new Float32Array(item.w),new Float32Array(item.calls||[]))
  } catch { $('store').textContent='此窗口内有效。' }
  return fresh()
}
const fish=resume()
const revision=()=>[fish.samples,fish.attempts,fish.answered,fish.declined,fish.quiet].join('/')
let lastSaved=revision()
function save(){
  if(revision()===lastSaved)return
  try {
    localStorage.setItem(KEY,JSON.stringify({n:fish.samples,w:Array.from(fish.weights()),calls:Array.from(fish.repertoire())}))
    lastSaved=revision()
  } catch { $('store').textContent='浏览器未允许保存，关闭后重置。' }
}
const timer=setInterval(save,1800)
addEventListener('pagehide',save)
const water=$('surface')
let seed=401, render=()=>{}, row=new Float32Array(14), last=0, current=null
let ptrX=0,ptrY=0,points=[], pulse=0, previous=fish.samples
const random=()=>{seed=seed*16807%2147483647;return seed/2147483647}
for(let i=0;i<82;i++){
  const t=document.createElement('b'),d=.7+random()**3*4
  t.style.cssText='height:'+d+'px;width:'+d+'px;left:'+random()*100+'%;top:'+random()*100+'%;opacity:'+(random()*.5+.14)
  $('dust').appendChild(t)
}
const replies=['自在巡游','靠近你','跟你歪头','跟着你的手','让开一点','缩进深处','接着游','正在小憩','向你游来','它在邀请你','它在等你','它又这样游了','它记住了','它给你留了些空间']
function place(e) {
  advanceTo(performance.now())
  const {left,top,width,height}=water.getBoundingClientRect()
  const x=e.clientX-left,y=e.clientY-top
  const scale=Math.min(height*1.65,width*1.04)
  ptrX=Math.max(-.23,Math.min(.23,(x-width/2)/scale))
  ptrY=Math.max(-.09,Math.min(.104,(height*.5-y)/scale))
  $('hand').style.left=x+'px';$('hand').style.top=y+'px'
  points.push([x,y,performance.now()])
  if(points.length>180)points.shift()
}
water.onpointerdown=e=>{
  if(current!==null || e.button!==0)return
  advanceTo(performance.now())
  current=e.pointerId;points=[]
  water.setPointerCapture(current)
  if(row[13]===7)fish.wake()
  $('hand').hidden=false;place(e)
}
water.onpointermove=e=>{if(e.pointerId===current)place(e)}
function release(e){
  if(e && e.pointerId!==current)return
  if(current!==null)advanceTo(performance.now())
  current=null;$('hand').hidden=true
  save()
}
water.onpointerup=release
water.onpointercancel=water.onlostpointercapture=release
function disconnect(){
  release()
  fish.step(1/60,false,false,0,0,1.36,0)
  last=0
}
document.addEventListener('visibilitychange',disconnect)
addEventListener('blur',disconnect)
$('reset').onclick=()=>{$('range').value=136;$('tilt').value=0;disconnect()}
let canAnswer=false, offeredAt=0, lastCalls=fish.attempts, lastYes=fish.answered, lastQuiet=fish.quiet
let feedback='', feedbackUntil=0
$('reply').onclick=()=>{
  advanceTo(performance.now())
  if(!fish.inviting || !canAnswer)return
  fish.wake()
  save()
}
function draw(){
  render(row)
  const now=performance.now()
  if(points.length || $('trail').hasAttribute('points')){
    points=points.filter(q=>now-q[2]<950)
    if(points.length)$('trail').setAttribute('points',points.map(q=>q[0]+','+q[1]).join(' '))
    else $('trail').removeAttribute('points')
  }
  if(previous!==fish.samples){pulse=now;previous=fish.samples}
  const set=(id,s)=>{if($(id).textContent!==s)$(id).textContent=s}
  if(lastCalls!==fish.attempts){
    lastCalls=fish.attempts;offeredAt=row[11];feedbackUntil=0
    save()
  }
  if(lastYes!==fish.answered || lastQuiet!==fish.quiet){
    feedback=lastYes<fish.answered?'它记住了你回应的游法':'它游开了，等一会儿再来'
    feedbackUntil=fish.attempts?now+2300:0
    lastYes=fish.answered;lastQuiet=fish.quiet;save()
  }
  const inviting=fish.inviting, state=row[13]
  canAnswer=inviting&&row[11]-offeredAt>.48
  water.classList.toggle('invite',inviting)
  $('reply').disabled=!canAnswer
  set('reply',canAnswer?'回应它':inviting?'它游过来了':'等它打招呼')
  set('calls','邀请 '+fish.attempts+' 次 · 回应 '+fish.answered+' 次')
  set('learn','动作学习 '+fish.samples+' 次')
  set('action',now<feedbackUntil?feedback:replies[state]||'自在巡游')
  const hint=inviting?(canAnswer?'按住水面半秒，或点「回应它」':'它正游向你，等它靠近'):
    state===7?'轻点水面叫醒它':state===6?'松开了，它还在沿着学到的方向游':
    current!==null?'继续移动，多示范几次':now<feedbackUntil?'你可以继续教它，或静静陪它一会儿':
    state===13?'等你想玩了，再教它画个圈':fish.attempts?'按住画圈教它游泳，也可以等它再来':'静静看几秒，让它先来找你'
  set('hint',hint)
  set('scene',inviting?'主动招呼':pulse>0 && now-pulse<320?'正在学习':fish.samples?'记得你的动作':'静静陪伴')
  set('meters',($('range').value/100).toFixed(2)+' m')
  set('degrees',$('tilt').value+'°')
}
// Integrate up to every pointer event, even when WebGL is slower than the input device.
function advanceTo(now) {
  const delta=last?(now-last)/1000:1/60
  if(delta<.001)return
  last=now
  const range=$('range').value/100, roll=Number($('tilt').value)
  if(delta>.22 || document.hidden){
    // A slow canvas can temporarily block a stationary slider. Pause the clock
    // instead of ending a call. Never bridge lost input or an inactive window.
    if(current!==null || document.hidden || delta>1)
      row=fish.step(1/60,false,false,0,0,range,roll)
    return
  }
  const n=Math.ceil(delta*60)
  for(let i=0;i<n;i++)row=fish.step(delta/n,true,current!==null,ptrX,ptrY,range,roll)
}
function tick() {
  advanceTo(performance.now())
  draw()
  requestAnimationFrame(tick)
}
// Only the two copies see the diagnostic input. The live model never trains on it.
function probe() {
  const models=[fresh(),new swimmer.Swim(fish.samples,fish.weights())]
  const free=$('testmode').value==='alone', frames=free?600:60
  const data=[],gaps=[0,0,0]
  for(let i=0;i<frames;i++){
    const x=-.14*Math.cos(Math.PI*i/59)
    const samples=models.map(m=>m.step(1/60,!free,!free,x,0,1.2,0).slice(4,7))
    for(let j=0;j<3;j++)gaps[j]=Math.max(gaps[j],Math.abs(samples[0][j]-samples[1][j]))
    data.push(samples)
  }
  const max=Math.max(...gaps),axis=gaps.indexOf(max),direction=['左右','上下','前后'][axis]
  const low=Math.min(...data.flatMap(d=>[d[0][axis],d[1][axis]]))
  const high=Math.max(...data.flatMap(d=>[d[0][axis],d[1][axis]]))
  const scale=72/Math.max(.03,high-low)
  for(const [i,id] of ['blank','trained'].entries()){
    const points=data.map((s,n)=>(12+476*n/(frames-1)).toFixed(1)+','+(48+(high*.5+low*.5-s[i][axis])*scale).toFixed(1))
    $(id).setAttribute('points',points.join(' '))
  }
  $('axis').textContent=(free?'10 秒自由巡游':'1 秒相同手势')+' · '+direction+'位置'
  $('plot').setAttribute('aria-label',$('axis').textContent+'对比')
  $('result').textContent=max>=.0005?direction+'最大差 '+(max*100).toFixed(1)+' 厘米':'此测试下路线重合'
  return max
}
$('probe').onclick=probe
$('testmode').onchange=probe
let pending=false,delay
function cancelForget(){pending=false;$('clear').textContent='忘记动作'}
$('clear').onclick=()=>{
 if(!pending){
   pending=true;$('clear').textContent='再次点击确认忘记'
   delay=setTimeout(cancelForget,3200);return
 }
 clearTimeout(delay)
 disconnect();fish.forget();pulse=0;previous=0;feedbackUntil=0;cancelForget();save();probe()
}
start().then(()=>{requestAnimationFrame(tick)}).catch(e=>{console.error(e);$('sorry').hidden=false})
