/** Resolved dependency inventory from package locks, Maven tree and NuGet assets; no downloads. */
import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'
import crypto from 'node:crypto'
const root=process.cwd()
const [output='audit/phase10/dependencies',mavenReport='.tools/phase10-maven-tree.json',androidReport='.tools/phase10-android-dependencies.txt',npmModules='frontend/node_modules']=process.argv.slice(2)
const out=path.resolve(root,output)
fs.mkdirSync(path.join(out,'licenses'),{recursive:true})
const components=new Map(), texts=new Map()
const read=p=>{try{return fs.readFileSync(p,'utf8')}catch{return ''}}
const xml=s=>s.replace(/<[^>]+>/g,'').replaceAll('&amp;','&').trim()
const tag=(s,t)=>xml(s.match(new RegExp(`<${t}(?:\\s[^>]*)?>([\\s\\S]*?)</${t}>`))?.[1]??'')
function archive(buffer) {
 const files=[]; let end=buffer.length-22
 while(end>=Math.max(0,buffer.length-65557)&&buffer.readUInt32LE(end)!==0x06054b50)end--
 if(end<0||end<buffer.length-65557)return files
 let pos=buffer.readUInt32LE(end+16), count=buffer.readUInt16LE(end+10)
 for(let i=0;i<count&&pos+46<=buffer.length;i++){
  if(buffer.readUInt32LE(pos)!==0x02014b50)break
  let method=buffer.readUInt16LE(pos+10),size=buffer.readUInt32LE(pos+20),nameLen=buffer.readUInt16LE(pos+28),extra=buffer.readUInt16LE(pos+30),comment=buffer.readUInt16LE(pos+32),offset=buffer.readUInt32LE(pos+42),name=buffer.subarray(pos+46,pos+46+nameLen).toString()
  files.push({name,read:()=>{let start=offset+30+buffer.readUInt16LE(offset+26)+buffer.readUInt16LE(offset+28);let data=buffer.subarray(start,start+size);return method===8?zlib.inflateRawSync(data,{maxOutputLength:4*1024*1024}):data}})
  pos+=46+nameLen+extra+comment
 }
 return files
}
function licenseText(component,name,content){
 if(content.length>1024*1024)return
 const hash=crypto.createHash('sha256').update(content).digest('hex'),file=`licenses/${hash}.txt`
 fs.writeFileSync(path.join(out,file),content)
 component.noticeFiles??=[]; if(!component.noticeFiles.includes(file))component.noticeFiles.push(file)
 texts.set(hash,{file,source:name})
}
function add(component){ const old=components.get(component.purl);if(old){old.contexts=[...new Set([...old.contexts,...component.contexts])];return old}components.set(component.purl,component);return component }
const lock=JSON.parse(read('frontend/package-lock.json'))
for(const [location,pkg]of Object.entries(lock.packages)){
 if(!location)continue
 const name=pkg.name??location.split('node_modules/').at(-1),folder=path.resolve(root,npmModules,location.replace(/^node_modules\//,''))
 const c=add({ecosystem:'npm',name,version:pkg.version,purl:`pkg:npm/${name.startsWith('@')?name.replace('@','%40'):name}@${pkg.version}`,declaredLicense:pkg.license??null,source:pkg.resolved??null,integrity:pkg.integrity??null,contexts:[pkg.dev?'build/test':'controller']})
 try{for(const file of fs.readdirSync(folder)){if(/^(license|licence|copying|notice)(\.|$)/i.test(file)&&fs.statSync(path.join(folder,file)).isFile())licenseText(c,`${name}/${file}`,fs.readFileSync(path.join(folder,file)))}}catch{}
}
const home=process.env.USERPROFILE??process.env.HOME,m2=path.join(home,'.m2/repository')
function mavenLicense(group,name,version,depth=0){
 if(depth>8)return []
 const pom=read(path.join(m2,group.replaceAll('.','/'),name,version,`${name}-${version}.pom`))
 const block=pom.match(/<licenses>([\s\S]*?)<\/licenses>/)?.[1]
 if(block)return [...block.matchAll(/<license>([\s\S]*?)<\/license>/g)].map(m=>({name:tag(m[1],'name'),url:tag(m[1],'url')}))
 const parent=pom.match(/<parent>([\s\S]*?)<\/parent>/)?.[1]
 return parent?mavenLicense(tag(parent,'groupId'),tag(parent,'artifactId'),tag(parent,'version'),depth+1):[]
}
function visit(node){
 if(node.groupId!=='dev.devdeck'){
 const c=add({ecosystem:'maven',name:`${node.groupId}:${node.artifactId}`,version:node.version,purl:`pkg:maven/${node.groupId}/${node.artifactId}@${node.version}`,declaredLicense:mavenLicense(node.groupId,node.artifactId,node.version),source:`https://repo1.maven.org/maven2/${node.groupId.replaceAll('.','/')}/${node.artifactId}/${node.version}/`,contexts:[['test','provided'].includes(node.scope)?`build/${node.scope}`:'host']})
 const jar=path.join(m2,node.groupId.replaceAll('.','/'),node.artifactId,node.version,`${node.artifactId}-${node.version}.jar`)
 try{for(const entry of archive(fs.readFileSync(jar)))if(/(?:^|\/)(?:LICENSE|NOTICE|COPYING)(?:[._-][^/]*)?$/i.test(entry.name))licenseText(c,`${c.name}/${entry.name}`,entry.read())}catch{}
 }
 for(const child of node.children??[])visit(child)
}
visit(JSON.parse(read(mavenReport)))
for(const project of ['DevDeck.Agent','DevDeck.Tray']){
 const assetsPath=`windows-agent/src/${project}/obj/project.assets.json`
 const assets=JSON.parse(read(assetsPath));const folders=Object.keys(assets.packageFolders)
 for(const [key,library]of Object.entries(assets.libraries)){
  if(library.type!=='package')continue
  const split=key.lastIndexOf('/'),name=key.slice(0,split),version=key.slice(split+1)
  const folder=folders.map(f=>path.join(f,library.path)).find(p=>fs.existsSync(p)); if(!folder)throw Error('NuGet package missing: '+name)
  const nuspec=fs.readdirSync(folder).find(f=>f.endsWith('.nuspec')),xmlText=read(path.join(folder,nuspec))
  const declared=tag(xmlText,'license'),repository=xmlText.match(/<repository[^>]*url="([^"]+)"[^>]*>/)?.[1]??tag(xmlText,'projectUrl')
  const c=add({ecosystem:'nuget',name,version,purl:`pkg:nuget/${name}@${version}`,declaredLicense:declared||null,source:repository,repositoryCommit:xmlText.match(/<repository[^>]*commit="([^"]+)"/)?.[1]??null,contexts:[project]})
  for(const file of fs.readdirSync(folder))if(/^(license|licence|notice|copying)(\.|$)/i.test(file)&&fs.statSync(path.join(folder,file)).isFile())licenseText(c,`${name}/${file}`,fs.readFileSync(path.join(folder,file)))
  for(const file of fs.readdirSync(folder).filter(f=>f.endsWith('.nupkg')))for(const entry of archive(fs.readFileSync(path.join(folder,file))))if(/(?:^|\/)(?:LICENSE|NOTICE|COPYING)(?:[._-][^/]*)?$/i.test(entry.name))licenseText(c,`${name}/${entry.name}`,entry.read())
 }
}
const gradle=read(androidReport)
for(const match of gradle.matchAll(/(?:\+---|\\---) ([\w.-]+):([\w.-]+):([\w.-]+)(?: -> ([\w.-]+))?/g)){
 const [,group,name,requested,resolved]=match,version=resolved??requested
 const folder=path.join(home,'.gradle/caches/modules-2/files-2.1',group,name,version)
 const files=[];try{for(const dir of fs.readdirSync(folder))for(const file of fs.readdirSync(path.join(folder,dir)))files.push(path.join(folder,dir,file))}catch{}
 const cached=path.join(out,'metadata',crypto.createHash('sha256').update(`pkg:maven/${group}/${name}@${version}`).digest('hex')+'.pom')
 const pom=read(files.find(f=>f.endsWith('.pom'))??cached)
 const parentFile = name==='core'&&group==='com.google.zxing'?'zxing-parent.pom':name==='listenablefuture'?'guava-parent.pom':null
 const licensePom = parentFile && !pom.includes('<licenses>') ? read(path.join(out,'upstream',parentFile)) : pom
 const c=add({ecosystem:'gradle',name:`${group}:${name}`,version,purl:`pkg:maven/${group}/${name}@${version}`,declaredLicense:[...licensePom.matchAll(/<license>([\s\S]*?)<\/license>/g)].map(m=>({name:tag(m[1],'name'),url:tag(m[1],'url')})),source:group.startsWith('androidx.')?`https://dl.google.com/dl/android/maven2/${group.replaceAll('.','/')}/${name}/${version}/`:`https://repo1.maven.org/maven2/${group.replaceAll('.','/')}/${name}/${version}/`,contexts:['android-runtime']})
 for(const file of files.filter(f=>/\.(aar|jar)$/.test(f)))try{for(const entry of archive(fs.readFileSync(file)))if(/(?:^|\/)(?:LICENSE|NOTICE|COPYING)(?:[._-][^/]*)?$/i.test(entry.name))licenseText(c,`${c.name}/${entry.name}`,entry.read())}catch{}
}
const list=[...components.values()].sort((a,b)=>a.purl.localeCompare(b.purl))
const review=list.filter(c=>!c.declaredLicense||Array.isArray(c.declaredLicense)&&!c.declaredLicense.length).map(c=>({purl:c.purl,reason:'License metadata missing; authoritative review required before public redistribution.'}))
fs.writeFileSync(path.join(out,'inventory.json'),JSON.stringify({formatVersion:1,scope:'Resolved components, including build/test dependencies. External runtimes and tools are not bundled. License metadata is evidence, not legal clearance.',components:list,unresolved:review},null,2)+'\n')
fs.writeFileSync(path.join(out,'sbom.cdx.json'),JSON.stringify({bomFormat:'CycloneDX',specVersion:'1.6',version:1,metadata:{component:{type:'application',name:'DEVDECK',version:JSON.parse(fs.readFileSync(path.join(root,'config/release.json'),'utf8')).version}},components:list.map(c=>({type:'library',name:c.name,version:c.version,purl:c.purl,'bom-ref':c.purl,properties:[{name:'devdeck:contexts',value:c.contexts.join(',')},{name:'devdeck:license-metadata',value:JSON.stringify(c.declaredLicense)}]}))},null,2)+'\n')
fs.writeFileSync(path.join(out,'README.md'),`# Resolved dependency evidence\n\nGenerated by scripts/dependency-inventory.mjs from installed authoritative package metadata and resolved build graphs. ${list.length} components; ${review.length} need missing-license review. Files under licenses/ retain upstream license/notice texts with content-addressed filenames; inventory.json associates texts with components. Metadata does not certify redistribution compliance. MPL source obligations and embedded native notices require manual release review. Java/.NET/PowerShell/ADB/installer tools/G-Helper are not bundled.\n`)
console.log(JSON.stringify({components:list.length,licenseTexts:texts.size,unresolved:review.length}))
