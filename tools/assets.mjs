// Builds assets from the official uBlock Origin / EasyList checkouts.
import fs from 'node:fs';
const S='/home/claude/src3/', O='/home/claude/qs/assets/';
const {builtinScriptlets}=await import(S+'uBlock/src/js/resources/scriptlets.js');
const red=(await import(S+'uBlock/src/js/redirect-resources.js')).default;
fs.writeFileSync(O+'scriptlets.dat',builtinScriptlets.map(s=>[s.name,(s.aliases||[]).join(','),(s.dependencies||[]).join(','),s.fn.name,s.fn.toString()].join('\u0002')).join('\u0001'));
let idx='';
for(const [n,d] of red){ if(n==='click2load.html')continue;
  fs.copyFileSync(S+'uBlock/src/web_accessible_resources/'+n,O+'res/'+n);
  idx+=[n,...[].concat(d.alias||[])].join('\t')+'\n';}
fs.writeFileSync(O+'resindex.txt',idx);
const u=['filters','filters-2020','filters-2021','filters-2022','filters-2023','filters-2024','filters-2025','filters-2026','filters-general','filters-mobile','quick-fixes','unbreak','privacy','resource-abuse'];
const e=['adservers','adservers_popup','allowlist','allowlist_dimensions','allowlist_general_hide','allowlist_popup','general_block','general_block_dimensions','general_block_popup','general_hide','specific_block','specific_block_popup','specific_hide','thirdparty','thirdparty_popup'];
const p=['trackingservers','trackingservers_general','trackingservers_international','trackingservers_thirdparty','trackingservers_mining','trackingservers_notifications'];
let man='';
const add=(n,src,url)=>{fs.copyFileSync(S+src,O+'lists/'+n);man+=n+'\t'+url+'\n'};
for(const x of e)add('el_'+x+'.txt',`easylist/easylist/easylist_${x}.txt`,`https://raw.githubusercontent.com/easylist/easylist/master/easylist/easylist_${x}.txt`);
for(const x of p)add('ep_'+x+'.txt',`easylist/easyprivacy/easyprivacy_${x}.txt`,`https://raw.githubusercontent.com/easylist/easylist/master/easyprivacy/easyprivacy_${x}.txt`);
for(const x of u)add('ub_'+x+'.txt',`uAssets/filters/${x}.txt`,`https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/${x}.txt`);
fs.writeFileSync(O+'lists.txt',man);
fs.copyFileSync('/home/claude/qs/tools/qs_own.txt',O+'lists/qs_own.txt');
fs.appendFileSync(O+'lists.txt','qs_own.txt\t\n');
