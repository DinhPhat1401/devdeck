import fs from 'node:fs'
const base='audit/phase10/dependencies/upstream';fs.mkdirSync(base,{recursive:true})
const sources={
 'naudio-license.txt':'https://raw.githubusercontent.com/naudio/NAudio/v2.2.1/license.txt',
 'qrcoder-license.txt':'https://raw.githubusercontent.com/codebude/QRCoder/v1.7.0/LICENSE.txt',
 'lhm-license.txt':'https://raw.githubusercontent.com/LibreHardwareMonitor/LibreHardwareMonitor/3d331e3370efb858411f19511373eff65a218701/LICENSE',
 'lhm-third-party.txt':'https://raw.githubusercontent.com/LibreHardwareMonitor/LibreHardwareMonitor/3d331e3370efb858411f19511373eff65a218701/THIRD-PARTY-NOTICES.txt',
 'blacksharp-license.txt':'https://raw.githubusercontent.com/Blacktempel/BlackSharp/c70b735c6cec123ee8a046ac4a0bc6c606f52cf0/LICENSE',
 'diskinfo-license.txt':'https://raw.githubusercontent.com/Blacktempel/DiskInfoToolkit/25319eae5781e75bcf141e844ceab2afe94d40ea/LICENSE',
 'ramspd-license.txt':'https://raw.githubusercontent.com/Blacktempel/RAMSPDToolkit/3b47b960e0830fef344624ad5e389675d5f0a1ce/LICENSE',
 'zxing-parent.pom':'https://repo1.maven.org/maven2/com/google/zxing/zxing-parent/3.5.3/zxing-parent-3.5.3.pom',
 'guava-parent.pom':'https://repo1.maven.org/maven2/com/google/guava/guava-parent/26.0-android/guava-parent-26.0-android.pom'
}
const results=[]
for(const [name,url]of Object.entries(sources))try{const r=await fetch(url,{signal:AbortSignal.timeout(15000),redirect:'error'});if(!r.ok)throw Error('HTTP '+r.status);fs.writeFileSync(base+'/'+name,await r.text());results.push({file:name,url,status:'RETRIEVED'})}catch{results.push({file:name,url,status:'REVIEW_REQUIRED'})}
fs.writeFileSync(base+'/sources.json',JSON.stringify(results,null,2)+'\n');console.log(results.map(r=>r.file+': '+r.status).join('\n'))
