// node durian/judge.test.js
const fs=require('fs'),path=require('path'),A=require('assert');
const html=fs.readFileSync(path.join(__dirname,'index.html'),'utf8'),grab=(a,b)=>{const i=html.indexOf(a),j=html.indexOf(b,i);A(i>=0&&j>i,'not found: '+a);return html.slice(i,j)};
// ใช้ KINDS และตัวช่วยวันที่จากแอปจริง
const run=new Function('S',grab('const KINDS=','const SIGNS=')+grab('const iso=','const th=')+grab('function judge(){','function art(c){')+
 `;let st={kind:'monthong',bloom:'',wet:'',dry:'',s:{},...S};if(S.ago!=null)st.bloom=iso(plus(new Date(),-S.ago));return judge()`);
const all=x=>({stem:x,pling:x,spine:x,spring:x,groove:x,knock:x});
let n=0;const t=(name,f)=>{f();n++;console.log('ok',name)};
t('ตารางงานวิจัย 106/113/120',()=>{for(const[d,p]of[[106,70],[113,80],[120,90]])A.equal(run({ago:d}).pct,p)});
t('แก่ 10% ออกเป็นเลขได้',()=>A.equal(run({ago:64}).t,'แก่ 10%'));
t('อายุมากขึ้น % ไม่ลดลง และอยู่ใน 0-100',()=>{for(const kind of['monthong','chanee','kradum','kanyao']){const s={};let q=0;for(let d=0;d<200;d++){const r=run({kind,ago:d,s});A(r.pct>=q&&r.pct<=100&&r.lo<=r.pct&&r.hi>=r.pct,kind+d);q=r.pct}}});
t('ช่วงครอบเลขเสมอ ทุกแบบ',()=>{for(const kind of['monthong','chanee','kradum','kanyao','puang'])for(let ago=0;ago<170;ago+=3)for(const x of[1,0,-1])for(const dry of['',20,31.9,32,40]){const r=run({kind,ago,s:all(x),wet:dry&&100,dry});if(r.pct!=null)A(r.lo<=r.pct&&r.pct<=r.hi&&r.pct>=0&&r.hi<=100,JSON.stringify([kind,ago,x,dry,r]))}});
t('เนื้อแห้งชนะทุกอย่าง',()=>{let r=run({ago:125,s:all(1),wet:100,dry:25});A(r.c==-1&&r.pct<70);r=run({ago:80,s:all(-1),wet:100,dry:35});A(r.c==1&&r.pct>=70);A.equal(run({wet:100,dry:35}).t,'แก่ 70% ขึ้นไป');A.equal(run({wet:100,dry:32}).c,1)});
t('ข้อมูลไม่พอ ไม่เดาเลข',()=>{A.equal(run({}).pct,null);A.equal(run({s:{stem:1,pling:1}}).pct,null);A.equal(run({kind:'puang',ago:120}).pct,null);A.equal(run({ago:-3}).pct,null)});
t('อาการอย่างเดียว',()=>{A.equal(run({s:all(1)}).pct,90);A.equal(run({s:all(-1)}).pct,50);A.equal(run({s:all(1)}).c,1);A.equal(run({s:all(-1)}).c,-1)});
t('ขัดกันแล้วเตือนและช่วงกว้างขึ้น',()=>{const a=run({ago:118}),b=run({ago:118,s:all(-1)});A.equal(b.c,0);A(b.hi-b.lo>a.hi-a.lo);A(b.w.includes('ขัดกัน'));A.equal(run({ago:90,s:all(1)}).c,0)});
t('ไม่บอกว่าแก่ก่อนถึงช่วงเก็บเกี่ยวของพันธุ์',()=>{for(const[kind,a]of[['monthong',114],['chanee',100],['kradum',90],['kanyao',120]]){for(let d=0;d<a;d++)A(run({kind,ago:d,s:all(1)}).c<1,kind+d);A.equal(run({kind,ago:a}).c,1)}});
t('อายุอย่างเดียวต้องเตือนให้ตรวจผล และบอกเมื่ออยู่นอกช่วงวิจัย',()=>{A(run({ago:122}).w.includes('อายุอย่างเดียว'));A(!run({ago:122,s:all(1)}).w.includes('อายุอย่างเดียว'));A(run({ago:64}).w.includes('นอกช่วง'));A(!run({ago:113}).w.includes('นอกช่วง'))});
console.log(n+' ผ่านทั้งหมด');
