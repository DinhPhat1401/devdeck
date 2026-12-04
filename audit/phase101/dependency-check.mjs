import fs from 'node:fs'
const entries=new Map();const [mavenReport='.tools/phase101-maven-tree.json',androidReport='.tools/phase101-android-deps.txt',output='audit/phase101/evidence/osv-queries.json']=process.argv.slice(2)
const add=(name,version,ecosystem)=>{if(!version||version.includes('${'))return;entries.set(ecosystem+':'+name+'@'+version,{package:{name,ecosystem},version})}
const walk=n=>{if(n.groupId!=='dev.devdeck')add(n.groupId+':'+n.artifactId,n.version,'Maven');for(const c of n.children??[])walk(c)}
walk(JSON.parse(fs.readFileSync(mavenReport,'utf8')))
const gradle=fs.readFileSync(androidReport,'utf8')
for(const m of gradle.matchAll(/(?:\+---|\\---) ([\w.-]+):([\w.-]+):([\w.-]+)(?: -> ([\w.-]+))?/g))add(m[1]+':'+m[2],m[4]??m[3],'Maven')
const queries=[...entries.values()],results=[]
for(let i=0;i<queries.length;i+=100){const batch=queries.slice(i,i+100);try{const r=await fetch('https://api.osv.dev/v1/querybatch',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({queries:batch}),signal:AbortSignal.timeout(25000)});if(!r.ok)throw Error('HTTP '+r.status);const data=await r.json();if(data.results?.length!==batch.length)throw Error('Incomplete results');data.results.forEach((value,j)=>results.push({query:batch[j],...value}))}catch(error){results.push(...batch.map(query=>({query,error:String(error)})))}}
fs.mkdirSync(output.replace(/[\\/][^\\/]+$/, ''),{recursive:true});fs.writeFileSync(output,JSON.stringify({source:'https://api.osv.dev/v1/querybatch',date:'2026-12-03',scope:'Resolved Maven/Gradle package coordinates only; advisory query is not exploitability or full legal/security clearance',results},null,2)+'\n');console.log(JSON.stringify({queries:queries.length,errors:results.filter(r=>r.error).length,matchedPackages:results.filter(r=>r.vulns?.length).length}))
