async function start(){
 const canvas=$('sea')
 const gl=canvas.getContext('webgl',{alpha:true,antialias:true,preserveDrawingBuffer:true})
 if(!gl)throw Error('WebGL')
 function shader(mode,code){
  const s=gl.createShader(mode)
  gl.shaderSource(s,code);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(s));return s
 }
 const pg=gl.createProgram()
 gl.attachShader(pg,shader(gl.VERTEX_SHADER,`
  attribute vec3 pos,nor;
  attribute vec2 uv;
  varying vec3 n;
  varying vec2 st;
  uniform vec3 root,rot,pivot,part,stretch;
  uniform float aspect,scale,breath;
  mat3 rotation(vec3 a) {
    vec3 c=cos(radians(a)),s=sin(radians(a));
    return mat3(c.z,s.z,0.,-s.z,c.z,0.,0.,0.,1.)*
           mat3(c.y,0.,-s.y,0.,1.,0.,s.y,0.,c.y)*
           mat3(1.,0.,0.,0.,c.x,s.x,0.,-s.x,c.x);
  }
  void main(){
    mat3 o=rotation(rot),p=rotation(part);
    vec3 v=o*((pivot+p*(pos*stretch))*vec3(1.,breath,1.))+root;
    float w=1.-v.z*.77;
    gl_Position=vec4(v.x*scale/aspect,v.y*scale-.015*w,-v.z,w);
    n=o*p*(nor/stretch);st=uv;
  }`))
 gl.attachShader(pg,shader(gl.FRAGMENT_SHADER,`
  precision mediump float;
  varying vec2 st;
  varying vec3 n;
  uniform sampler2D image;
  void main(){
    vec3 normal=normalize(n);
    vec3 c=texture2D(image,st).rgb;
    float d=max(dot(normal,normalize(vec3(-.34,.68,1.))),0.);
    float rim=pow(1.-max(0.,normal.z),2.);
    float spec=pow(max(dot(normal,normalize(vec3(-.3,.65,1.))),0.),34.);
    vec3 light=vec3(.75,.81,.86)+vec3(.32,.28,.21)*d;
    gl_FragColor=vec4(c*light+rim*vec3(.1,.22,.23)+.085*spec,1.);
  }`))
 gl.linkProgram(pg)
 if(!gl.getProgramParameter(pg,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(pg))
 gl.useProgram(pg)
 const un=Object.fromEntries('root rot pivot part stretch aspect scale breath'.split(' ').map(k=>[k,gl.getUniformLocation(pg,k)]))
 const buf=Uint8Array.from(atob(asset),ch=>ch.charCodeAt(0)),size=new DataView(buf.buffer).getUint32(12,true)
 const glb=JSON.parse(new TextDecoder().decode(buf.subarray(20,20+size))),base=28+size
 function segment(i){const v=glb.bufferViews[i],t=base+(v.byteOffset||0);return buf.subarray(t,t+v.byteLength)}
 const texture=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,texture)
 const blob=new Blob([segment(glb.images[0].bufferView)],{type:'image/png'})
 const picture=await createImageBitmap(blob)
 gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,picture);gl.generateMipmap(gl.TEXTURE_2D)
 gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR_MIPMAP_LINEAR)
 const build=(id,target)=>{
  const a=glb.accessors[id],bo=gl.createBuffer()
  gl.bindBuffer(target,bo);gl.bufferData(target,segment(a.bufferView),gl.STATIC_DRAW)
  return {bo,type:a.componentType,off:a.byteOffset||0,count:a.count}
 }
 const parts=glb.nodes.filter(n=>n.mesh!==undefined).map(n=>{
  const prim=glb.meshes[n.mesh].primitives[0],a=prim.attributes
  const attrs=[['pos',a.POSITION,3],['nor',a.NORMAL,3],['uv',a.TEXCOORD_0,2]].map(([name,id,len])=>{
   let loc=gl.getAttribLocation(pg,name);gl.enableVertexAttribArray(loc)
   return {loc,len,...build(id,gl.ARRAY_BUFFER)}
  })
  return {name:n.name,pivot:n.translation,attrs,ix:build(prim.indices,gl.ELEMENT_ARRAY_BUFFER)}
 })
 gl.enable(gl.DEPTH_TEST)
 gl.clearColor(0,0,0,0)
 const {sin,cos,min,max,abs}=Math
 render=row=>{
  const ratio=min(1.6,devicePixelRatio||1),W=Math.round(canvas.clientWidth*ratio),H=Math.round(canvas.clientHeight*ratio)
  if(W!==canvas.width||H!==canvas.height){canvas.width=W;canvas.height=H}
  gl.viewport(0,0,W,H);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
  const [r,roll,hand,hy,x,y,z,vx,vy,tilt,phase,t]=row
  const b=sin(phase*.5),flap=sin(phase)*(row[13]===7?4:15)+(row[13]===5?-29:0),bank=-vx*30+tilt
  const blink=row[13]===7?.065:min(1,max(.07,abs(t%4.13-3.8)*10)),pulse=1+(row[14]||0)+.085*sin(phase*1.5)
  const s=min(3.05,1.94*W/H)
  gl.uniform1f(un.aspect,W/H);gl.uniform1f(un.breath,1+.026*b);gl.uniform1f(un.scale,s)
  gl.uniform3f(un.root,x,y+.005*b-.023,z);gl.uniform3f(un.rot,-vy*34+3*b,vx*93,bank)
  $('rings').style.left=(50+x*s*50*H/W)+'%'
  $('rings').style.top=(50-y*s*50)+'%'
  $('glow').style.background='radial-gradient(ellipse at '+(50+x*s*50*H/W)+'% '+(50-y*s*50)+'%,#79fffa2b,transparent 44%)'
  for(const p of parts){
   const name=p.name
   gl.uniform3fv(un.pivot,p.pivot)
   if(name==='Tail') gl.uniform3f(un.part,6*sin(phase-.8),21*cos(phase*.72),-bank)
   else gl.uniform3f(un.part,0,0,name==='WingL'?-flap:name==='WingR'?flap:0)
   if(name==='Heart')gl.uniform3f(un.stretch,pulse,pulse,pulse)
   else gl.uniform3f(un.stretch,1,name.startsWith('Eye')?blink:1,1)
   for(const a of p.attrs){gl.bindBuffer(gl.ARRAY_BUFFER,a.bo);gl.vertexAttribPointer(a.loc,a.len,a.type,false,0,a.off)}
   gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,p.ix.bo)
   gl.drawElements(gl.TRIANGLES,p.ix.count,p.ix.type,p.ix.off)
  }
 }
 draw()
}