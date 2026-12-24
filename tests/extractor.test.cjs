// Run: node tests/extractor.test.cjs (with Node.js installed).
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const src = fs.readFileSync(path.join(__dirname,'../app/src/main/assets/extract.js'),'utf8');
const el=(t='',opts={})=>({innerText:t,children:[],getClientRects:()=>opts.hidden?[]:[{}],getAttribute:n=>opts[n]||'',...opts});
const doc=(m={})=>({querySelectorAll:q=>m[q]||[],querySelector:q=>(m[q]||[])[0]||null});
const cx='mooc2-ans.chaoxing.com';
function run(host,d,page='/'){return JSON.parse(Function("document","location","getComputedStyle","URL","return "+src)(d,{hostname:host,href:'https://'+host+page},()=>({visibility:"visible",opacity:"1"}),URL));}
const pending=el("作业一\n未交\n剩余90小时30分钟");
const graded=el("题目二\n待批阅");
const hidden=el("不应读取\n未交",{hidden:true});
const aria=el("查看",{ "aria-label":"作业三 ; 已完成" });
const frame=el("",{tagName:"IFRAME",id:"frame_content-zy",src:"https://mooc2-ans.chaoxing.com/mooc2-ans/work/list"});
const course=el("数学分析",{href:"https://mooc1-1.chaoxing.com/mooc-ans/visit/stucoursemiddle?courseid=123"});
const parent=el("待办事项\n习题一\n作业\n2026-12-28",{parentElement:el()});const label=el("待办事项",{parentElement:parent});
const cases=[
["明确无待办","1906.usst.edu.cn",doc({"h1,h2,h3,h4,span,div,p":[el("待办事项",{parentElement:el("待办事项\n暂无待办")})]}),r=>r.kind==="dashboard-empty"&&r.rows.length===0],
["加载中的待办不算空","1906.usst.edu.cn",doc({"h1,h2,h3,h4,span,div,p":[el("待办事项",{parentElement:el("待办事项\n加载中")})]}),r=>r.kind==="unknown"],
["学习通作业标题、状态、倒计时、去重",cx,doc({a:[pending,pending,graded,hidden,aria]}),r=>r.kind==="work"&&r.rows.length===3&&r.rows[0].title==="作业一"&&r.rows[0].deadline==="剩余90小时30分钟"&&r.rows[2].title==="作业三"],
["跨域作业框架定位",cx,doc({"iframe":[frame],"iframe[src]":[frame]}),r=>r.kind==="frame"&&r.frame===frame.src],
["课程链接去重","i.chaoxing.com",doc({"a[href]":[course,course]}),r=>r.kind==="courses"&&r.courses.length===1],
["一网畅学待办","1906.usst.edu.cn",doc({"h1,h2,h3,h4,span,div,p":[label]}),r=>r.kind==="dashboard"&&r.rows.length===1&&r.rows[0].title==="习题一"],
["登录页面不会提取",cx,doc({"input[type=password]":[el()],"a":[pending]}),r=>r.kind==="login"&&r.rows.length===0],
["错误域名不提取","evilchaoxing.com",doc({a:[pending]}),r=>r.kind==="unknown"&&r.rows.length===0],
["不明确页面保留未知",cx,doc(),r=>r.kind==="unknown"&&r.rows.length===0]
];
for(const [name,host,d,ok] of cases){ const result=run(host,d); assert.ok(ok(result),name+': '+JSON.stringify(result)); console.log('PASS '+name); }
const emptyWorkPage=doc({"p,span,div":[el("暂无作业")]});
assert.equal(run(cx,emptyWorkPage,"/mooc2-ans/work/list").kind,"work-empty");
assert.equal(run(cx,emptyWorkPage,"/base").kind,"unknown");
console.log("PASS 学习通明确空作业与未知页面分开");

