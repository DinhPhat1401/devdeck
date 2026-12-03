import fs from 'node:fs'; import crypto from 'node:crypto'
const directory='audit/phase10/dependencies/metadata'; fs.mkdirSync(directory,{recursive:true})
const inventory=JSON.parse(fs.readFileSync('audit/phase10/dependencies/inventory.json','utf8'))
const pending=inventory.components.filter(c=>c.ecosystem==='gradle'&&(!c.declaredLicense||!c.declaredLicense.length))
let fetched=0,failed=0
for(let i=0;i<pending.length;i+=6)await Promise.all(pending.slice(i,i+6).map(async c=>{
 const name=c.name.split(':')[1],url=c.source+name+'-'+c.version+'.pom'
 try { const response=await fetch(url,{signal:AbortSignal.timeout(20000),redirect:'error'}); if(!response.ok)throw Error('HTTP '+response.status);const text=await response.text();if(text.length>1048576||!text.includes('<project'))throw Error('Not a bounded POM');fs.writeFileSync(directory+'/'+crypto.createHash('sha256').update(c.purl).digest('hex')+'.pom',text);fetched++ }catch{failed++}
}))
console.log(JSON.stringify({requested:pending.length,fetched,failed}))
