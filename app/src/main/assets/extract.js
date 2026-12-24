(() => {
  // Read rendered content only. No form values, cookies, network or hidden data.
  const visible = e => !!(e && e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden' && getComputedStyle(e).opacity !== '0');
  const tidy = s => (s || '').replace(/\s+/g, ' ').trim();
  const lines = e => (e.innerText || '').split(/\n+/).map(tidy).filter(Boolean);
  const data = {kind:'unknown', rows:[], courses:[], frame:'', menu:false};
  const host=location.hostname;
  if (!/^(?:[a-z0-9-]+\.)*chaoxing\.com$/.test(host) && host !== '1906.usst.edu.cn') return JSON.stringify(data);
  if (document.querySelector('input[type=password]') && visible(document.querySelector('input[type=password]'))) { data.kind='login'; return JSON.stringify(data); }
  const isCx = host.endsWith('.chaoxing.com') || host === 'chaoxing.com';
  const docs=[document];
  for (const f of document.querySelectorAll('iframe')) {
    if (!visible(f)) continue;
    try { if(f.contentDocument && f.contentDocument.body) docs.push(f.contentDocument); } catch {}
  }
  function safeLink(a) {
    try {
      const target=a.href || (a.tagName==='IFRAME' ? a.src : '');
      if (!target) return '';
      let u=new URL(target);
      if(u.protocol !== 'https:' || !/^(?:[a-z0-9-]+\.)*chaoxing\.com$/.test(u.hostname)) return '';
      return u.href;
    } catch {return '';}
  }
  if(isCx) {
    for (const doc of docs) {
      for (const a of doc.querySelectorAll('a[href]')) {
        if (!visible(a)) continue;
        const href=safeLink(a), name=tidy(a.innerText || a.getAttribute('aria-label') || a.title);
        if(href && name && /\/(?:mooc-ans\/visit\/stucoursemiddle|mooc2-ans\/mycourse\/stu|mooc-ans\/mycourse\/stu)/.test(href)) data.courses.push({name,href});
      }
      const work=Array.from(doc.querySelectorAll('a')).filter(a=>visible(a)&&tidy(a.innerText)==='作业');
      if(work.length===1) data.menu=true;
      for(const a of doc.querySelectorAll('a')) {
        if(!visible(a)) continue;
        let ls=lines(a);
        let state=ls.find(s=>/^(未交|已完成|待批阅|已提交|已截止|待提交|已退回|重做|已批阅)$/.test(s));
        let title=ls.find(s=>s!==state&&!/^(智能分析|查看|作业)$/.test(s)&&!/^(剩余|截止[:：]|截止时间|结束时间|已过期)/.test(s));
        {
          const m=tidy(a.getAttribute('aria-label')).match(/^(.+?)\s*[;；]\s*(未交|已完成|待批阅|已提交|已截止|待提交|已退回|重做|已批阅)$/);
          if (m) {title=m[1];state=m[2];}
        }
        if(!state || !title) continue;
        const deadline=ls.find(s=>/剩余|截止:|截止：|结束时间|截止时间|已过期/.test(s))||'';
        data.rows.push({title:title.slice(0,180),state,deadline:deadline.slice(0,100)});
      }
    }
    const workPath = /^\/mooc(?:2)?-ans\/work\//.test(new URL(location.href).pathname);
    const emptyWork = workPath && Array.from(document.querySelectorAll('p,span,div'))
      .some(e => visible(e) && e.children.length===0 && /^(暂无作业|没有作业|暂无作业记录)$/.test(tidy(e.innerText)));
    if(data.rows.length) data.kind='work';
    else if(emptyWork) data.kind='work-empty';
    else if(data.courses.length) data.kind='courses';
    else {
      // Only frames identified by the actual course/work page, never auth frames.
      for(const f of document.querySelectorAll('iframe[src]')) {
        if(!visible(f)) continue;
        const href=safeLink(f);
        if(href && (/\/visit\/interaction\?/.test(href) || f.id==='frame_content-zy')) {data.frame=href;break;}
      }
      if(data.frame) data.kind='frame';
      else if(data.menu) data.kind='course';
    }
  } else {
    // Identify the actual dashboard heading; retain unknown status explicitly.
    const labels=Array.from(document.querySelectorAll('h1,h2,h3,h4,span,div,p')).filter(e=>visible(e)&&tidy(e.innerText)==='待办事项'&&e.children.length===0);
    if(labels.length===1) {
      const sectionLines=labels[0].parentElement ? lines(labels[0].parentElement) : [];
      const explicitlyEmpty=sectionLines.length===2 && sectionLines[0]==='待办事项'
        && /^(暂无待办事项|暂无待办|没有待办事项)$/.test(sectionLines[1]);
      let p=labels[0];
      for(let i=0;i<6 && p.parentElement;i++,p=p.parentElement) {
        const ls=lines(p);
        if(ls.length>80) break;
        let found=[];
        for(let j=1;j<ls.length;j++) {
          if(/^(作业|測驗|测验|测试|考试)$/.test(ls[j]) && ls[j-1] && !/^(待办事项|暂无|更多)$/.test(ls[j-1])) {
            const title=ls[j-1];
            const deadline=ls.slice(j+1,j+4).find(s=>/截止|剩余|20\d{2}[-/年]/.test(s))||'';
            found.push({title:title.slice(0,180),state:'待办（平台未核实提交状态）',deadline:deadline.slice(0,100)});
          }
        }
        if(found.length>data.rows.length) data.rows=found;
      }
      data.kind=data.rows.length?'dashboard':explicitlyEmpty?'dashboard-empty':'unknown';
    }
  }
  data.rows=Array.from(new Map(data.rows.map(x=>[JSON.stringify([x.title,x.state,x.deadline]),x])).values());
  data.courses=Array.from(new Map(data.courses.map(x=>[x.href,x])).values()).slice(0,50);
  return JSON.stringify(data);
})()

