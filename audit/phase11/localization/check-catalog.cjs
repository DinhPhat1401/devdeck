const fs=require('node:fs'),path=require('node:path')
const root=path.resolve(__dirname,'../../..')
const ts=require(path.join(root,'frontend/node_modules/typescript'))
const catalog=JSON.parse(fs.readFileSync(path.join(root,'shared/localization/vi.json'),'utf8'))
const technical=new Set(['Dashboard','Deck','Backend','Browser','CPU','DECK','DEV','HOST','JVM collections','Profile','RAM','USB','Wi-Fi','Widget','Windows Agent','ms','ms (','p50','s','· p95','· p99'])
const keys=new Set()
function files(dir){return fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>e.isDirectory()?files(path.join(dir,e.name)):[path.join(dir,e.name)])}
for(const file of files(path.join(root,'frontend/src')).filter(f=>/\.(ts|tsx)$/.test(f)&&!f.includes('.test.'))){
 const source=fs.readFileSync(file,'utf8'),tree=ts.createSourceFile(file,source,ts.ScriptTarget.Latest,true,file.endsWith('.tsx')?ts.ScriptKind.TSX:ts.ScriptKind.TS)
 function add(node){if(node&&ts.isStringLiteralLike(node)&&/[A-Za-z]/.test(node.text))keys.add(node.text.trim())}
 function visit(node){
  if(ts.isCallExpression(node)&&node.expression.getText(tree)==='t')add(node.arguments[0])
  if(ts.isPropertyAssignment(node)&&['title','label'].includes(node.name.getText(tree)))add(node.initializer)
  if(ts.isCallExpression(node)&&node.expression.getText(tree)==='entry'){add(node.arguments[0]);add(node.arguments[2])}
  ts.forEachChild(node,visit)
 }visit(tree)
}
const missing=[...keys].filter(key=>!Object.hasOwn(catalog,key)&&!technical.has(key)&&!key.startsWith('DEVDECK')).sort()
if(missing.length){console.error(JSON.stringify({missing},null,2));process.exitCode=1}
else console.log(JSON.stringify({status:'PASS',catalogEntries:Object.keys(catalog).length,staticUiKeys:keys.size,policy:'Technical identifiers and user data preserved; external diagnostic prose is not rewritten'}))
