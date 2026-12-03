import fs from 'node:fs'
const data=JSON.parse(fs.readFileSync('audit/phase101/evidence/osv-queries.json','utf8'))
const ids=[...new Set(data.results.flatMap(r=>r.vulns??[]).map(v=>v.id))]
fs.mkdirSync('audit/phase101/evidence/advisories',{recursive:true})
const summary=[]
for(let i=0;i<ids.length;i+=6)await Promise.all(ids.slice(i,i+6).map(async id=>{try{const r=await fetch('https://api.osv.dev/v1/vulns/'+id,{signal:AbortSignal.timeout(20000)});if(!r.ok)throw Error('HTTP '+r.status);const value=await r.json();fs.writeFileSync('audit/phase101/evidence/advisories/'+id+'.json',JSON.stringify(value,null,2)+'\n');summary.push({id,summary:value.summary,aliases:value.aliases,severity:value.database_specific?.severity,withdrawn:value.withdrawn,affected:value.affected?.map(a=>({package:a.package,ranges:a.ranges}))})}catch{summary.push({id,error:'Query failed'})}}))
fs.writeFileSync('audit/phase101/evidence/advisory-summary.json',JSON.stringify(summary,null,2)+'\n');console.log(JSON.stringify({advisories:ids.length,queryErrors:summary.filter(x=>x.error).length}));console.log(summary.map(x=>x.id+' '+x.severity+' '+x.summary).join('\n'))
