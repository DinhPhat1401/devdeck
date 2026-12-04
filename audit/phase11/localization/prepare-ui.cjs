// One-time syntax-aware migration. Never translates API keys, values or event-handler arguments.
const fs = require('node:fs'), path = require('node:path')
const root = path.resolve(__dirname, '../../..')
const ts = require(path.join(root, 'frontend/node_modules/typescript'))
const keys = new Set(JSON.parse(fs.readFileSync(path.join(__dirname,'frontend-keys.json'),'utf8')))
function files(dir) { return fs.readdirSync(dir, { withFileTypes: true }).flatMap(e => e.isDirectory() ? files(path.join(dir,e.name)) : [path.join(dir,e.name)]) }
function normalize(text) {
  const lines=text.replaceAll('\r','').split('\n'), last=lines.findLastIndex(line=>/\S/.test(line))
  return lines.map((line,i)=>{let s=line.replaceAll('\t',' ');if(i>0)s=s.trimStart();if(i<lines.length-1)s=s.trimEnd();return s+(s&&i<last?' ':'')}).join('')
    .replace(/&(amp|lt|gt|quot|apos|nbsp);/g,(_,key)=>({amp:'&',lt:'<',gt:'>',quot:'"',apos:"'",nbsp:'\u00a0'}[key]))
    .replace(/&#(x[0-9a-f]+|\d+);/gi,(_,n)=>String.fromCodePoint(n[0]==='x'?parseInt(n.slice(1),16):Number(n)))
}
for(const file of files(path.join(root,'frontend/src')).filter(f=>f.endsWith('.tsx')&&!f.includes('.test.')&&!f.endsWith('LanguageSelector.tsx'))) {
  const source=fs.readFileSync(file,'utf8'), tree=ts.createSourceFile(file,source,ts.ScriptTarget.Latest,true,ts.ScriptKind.TSX)
  const edits=[], owners=new Set()
  function component(node) { for(let p=node;p;p=p.parent)if(ts.isFunctionLike(p)&&p.body&&p.name){return /^[A-Z]/.test(p.name.getText(tree))?p:null}return null }
  function literal(node) { return ts.isStringLiteralLike(node)&&/[A-Za-z]/.test(node.text) }
  function replace(node,value,owner) { edits.push({start:node.getStart(tree),end:node.end,value});owners.add(owner) }
  function text(source) { keys.add(source.trim());return `t(${JSON.stringify(source)})` }
  function expression(node,owner) {
    if(ts.isParenthesizedExpression(node)){expression(node.expression,owner);return}
    if(literal(node)) { replace(node,text(node.text),owner);return }
    if(ts.isTemplateExpression(node)) {
      const parts=[node.head.text,...node.templateSpans.map(span=>span.literal.text)];
      if(parts.some(part=>/[A-Za-z]/.test(part))){let key=parts[0];node.templateSpans.forEach((span,index)=>{key+=`{${index}}`+span.literal.text});keys.add(key.trim());replace(node,`t(${JSON.stringify(key)}, ${node.templateSpans.map(span=>`String(${span.expression.getText(tree)})`).join(', ')})`,owner)}
      return
    }
    if(ts.isConditionalExpression(node)){expression(node.whenTrue,owner);expression(node.whenFalse,owner);return}
    if(ts.isBinaryExpression(node)&&[ts.SyntaxKind.QuestionQuestionToken,ts.SyntaxKind.BarBarToken,ts.SyntaxKind.PlusToken].includes(node.operatorToken.kind)){expression(node.left,owner);expression(node.right,owner)}
  }
  function visit(node) {
    const owner=component(node)
    if(owner&&ts.isJsxText(node)) {const value=normalize(node.getFullText(tree));if(/[A-Za-z]/.test(value)){edits.push({start:node.pos,end:node.end,value:`{${text(value)}}`});owners.add(owner)}}
    if(owner&&ts.isJsxAttribute(node)&&['title','label','placeholder','aria-label','alt','detail','message'].includes(node.name.getText(tree))&&node.initializer) {
      if(literal(node.initializer))replace(node.initializer,`{${text(node.initializer.text)}}`,owner)
      else if(ts.isJsxExpression(node.initializer)&&node.initializer.expression)expression(node.initializer.expression,owner)
    }
    if(owner&&ts.isJsxExpression(node)&&node.expression&&!ts.isJsxAttribute(node.parent))expression(node.expression,owner)
    ts.forEachChild(node,visit)
  }
  visit(tree)
  if(!edits.length)continue
  for(const owner of owners)if(!/const t = useT\(\)/.test(owner.body.getText(tree).slice(0,100)))edits.push({start:owner.body.getStart(tree)+1,end:owner.body.getStart(tree)+1,value:'\n  const t = useT()'})
  // Nested expression traversal can visit the same literal twice; use one edit per range.
  const unique=[...new Map(edits.map(e=>[`${e.start}:${e.end}`,e])).values()].sort((a,b)=>b.start-a.start)
  let output=source;for(const edit of unique)output=output.slice(0,edit.start)+edit.value+output.slice(edit.end)
  let module=path.relative(path.dirname(file),path.join(root,'frontend/src/i18n')).replaceAll('\\','/');if(!module.startsWith('.'))module='./'+module
  fs.writeFileSync(file,(source.includes('import { useT }')?'':`import { useT } from '${module}'\n`)+output)
}
fs.writeFileSync(path.join(__dirname,'frontend-keys.json'),JSON.stringify([...keys].sort(),null,2)+'\n')
console.log(`Migrated static JSX text; ${keys.size} catalog keys. Review data-derived labels separately.`)
