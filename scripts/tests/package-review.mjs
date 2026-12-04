import fs from 'node:fs'
import path from 'node:path'
const root=fs.realpathSync(process.argv[2]??'')
const output=process.argv[3]??'audit/phase10/evidence/package-review.json'
const findings=[],files=[]
function walk(directory){for(const entry of fs.readdirSync(directory,{withFileTypes:true})){const full=path.join(directory,entry.name);if(entry.isSymbolicLink()){findings.push({path:path.relative(root,full),category:'symbolic-link'});continue}if(entry.isDirectory())walk(full);else files.push(full)}}
walk(root)
for(const full of files){
 const name=path.relative(root,full).replaceAll('\\','/')
 if(/(?:^|\/)(?:production\.json|secrets\.dpapi\.json|paired-devices\.json|server-id|adb-selection\.json|local\.properties|\.env(?:\..*)?)$/i.test(name)||/\.(p12|pfx|jks|keystore|key|pdb)$/i.test(name))findings.push({path:name,category:'private-or-build-material'})
 if(/\.(json|md|txt|ps1|properties|xml|yml|yaml|html|js|css|svg|config)$/i.test(name)){
  const text=fs.readFileSync(full,'utf8')
  if(/-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----/.test(text))findings.push({path:name,category:'private-key'})
  if(/\b[A-Z]:[\\/]+Users[\\/]+(?!Public\b|Default\b|All Users\b|<)[^\\/"'\s]+/i.test(text))findings.push({path:name,category:'personal-directory-review'})
  for(const variable of ['COMPUTERNAME','USERNAME']){const value=process.env[variable];if(value&&value.length>=5&&text.toLowerCase().includes(value.toLowerCase()))findings.push({path:name,category:'current-user-or-host-review'})}
 }
}
const result={scope:'Extracted Windows candidate text/config paths; limited pattern review, not proof of secret absence.',files:files.length,status:findings.length?'REVIEW_REQUIRED':'NO_PATTERN_FINDINGS',findings}
fs.mkdirSync(path.dirname(output),{recursive:true});fs.writeFileSync(output,JSON.stringify(result,null,2)+'\n')
console.log(JSON.stringify({files:files.length,status:result.status,findingPaths:[...new Set(findings.map(x=>x.path))]}))
if(findings.length)process.exitCode=1
