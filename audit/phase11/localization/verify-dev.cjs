const fs=require('node:fs/promises'),path=require('node:path'),{pathToFileURL}=require('node:url'),crypto=require('node:crypto')
async function main(){
 const root=path.resolve(__dirname,'../../..'),frontend=path.join(root,'frontend')
 const {createServer}=await import(pathToFileURL(path.join(frontend,'node_modules/vite/dist/node/index.js')).href)
 const fixture=path.join(root,'.tools','locale-denied-'+crypto.randomUUID()+'.txt')
 await fs.writeFile(fixture,'PRIVATE_FIXTURE_NOT_SECRET')
 const server=await createServer({root:frontend,configFile:path.join(frontend,'vite.config.ts'),server:{host:'127.0.0.1',port:0}})
 try{
  await server.listen();const port=server.httpServer.address().port,base='http://127.0.0.1:'+port
  const shared=await fetch(base+'/@fs/'+path.join(root,'shared/localization/vi.json').replaceAll('\\','/'))
  if(shared.status!==200||!(await shared.text()).includes('Cài đặt'))throw Error('Shared locale not served in dev')
  const denied=await fetch(base+'/@fs/'+fixture.replaceAll('\\','/'))
  if(denied.status!==403||(await denied.text()).includes('PRIVATE_FIXTURE_NOT_SECRET'))throw Error('Repository runtime scope exposed')
  console.log('PASS: shared catalog available to Vite development; unrelated .tools fixture denied; loopback listener closed after verification.')
 }finally{await server.close();await fs.unlink(fixture)}
}
main().catch(error=>{console.error(error.message);process.exitCode=1})
