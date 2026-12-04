/* Include in the SAME Tipax extension content scripts. Call tipaxSendToAndroid(rows). */
(function(){
  function request(cmd,deviceId,rows,title){return new Promise((resolve,reject)=>{
    chrome.runtime.sendMessage({type:'TIPAX_ANDROID',cmd,deviceId,rows,title},r=>{
      if(chrome.runtime.lastError)return reject(Error(chrome.runtime.lastError.message));
      if(!r)return reject(Error('بدون پاسخ'));if(r.error)return reject(Error(r.error));resolve(r);
    });
  });}
  const sleep=ms=>new Promise(r=>setTimeout(r,ms));
  function chooseDevice(history){
    return new Promise(resolve=>{
      const shade=document.createElement('div');
      shade.style.cssText='position:fixed;z-index:2147483647;inset:0;background:#0008;display:flex;align-items:center;justify-content:center;direction:rtl;font-family:tahoma,sans-serif;';
      const panel=document.createElement('div');
      panel.style.cssText='background:white;color:#17372d;border-radius:18px;padding:20px;width:360px;max-width:90vw;box-shadow:0 15px 45px #0005';
      const title=document.createElement('h3');title.textContent='ارسال به اپلیکیشن اندروید';panel.appendChild(title);
      const subtitle=document.createElement('p');subtitle.textContent='گوشی‌های قبلی را انتخاب کن یا شناسه ۸ رقمی جدید وارد کن.';panel.appendChild(subtitle);
      const list=document.createElement('div');list.style.cssText='max-height:160px;overflow:auto;';
      function finish(v){shade.remove();resolve(v);}
      function makeButton(text,onClick){
        const btn=document.createElement('button');btn.type='button';btn.textContent=text;
        btn.style.cssText='width:100%;padding:11px;margin:3px 0;background:#e6f5f0;border:0;border-radius:10px;cursor:pointer;text-align:right;font:inherit;color:#006b50;';
        btn.addEventListener('click',onClick);return btn;
      }
      history.forEach(id=>list.appendChild(makeButton('📱 '+id,()=>finish(id))));panel.appendChild(list);
      const input=document.createElement('input');input.type='text';input.inputMode='numeric';input.maxLength=8;input.placeholder='شناسه دستگاه جدید';
      input.style.cssText='box-sizing:border-box;width:100%;padding:12px;margin:10px 0;border:1px solid #9eb6ad;border-radius:10px;font:inherit;direction:ltr;text-align:center;';
      panel.appendChild(input);
      panel.appendChild(makeButton('ارسال به شناسه واردشده',()=>{
        const id=input.value.trim();if(!/^\\d{8}$/.test(id)){input.style.borderColor='red';return;}finish(id);
      }));
      panel.appendChild(makeButton('انصراف',()=>finish(null)));
      shade.appendChild(panel);document.body.appendChild(shade);
    });
  }
  window.tipaxSendToAndroid=async function(rows,title='گیرندگان تیپاکس'){
    if(!Array.isArray(rows)||rows.length===0){alert('ابتدا لیست شماره‌ها را بازخوانی کن');return;}
    const known=await chrome.storage.local.get('tipaxApprovedPhones');
    const id=await chooseDevice(Object.keys(known.tipaxApprovedPhones||{}));
    if(!id)return;
    try {
      let outcome=await request('send',id,rows,title);
      if(outcome.status==='unpaired'){
        await request('pair',id);
        alert('درخواست اتصال برای گوشی '+id+' ثبت شد. در برنامه تیپاکس گوشی، اتصال را تأیید کن.');
        let connected=false;
        for(let i=0;i<90;i++){
          await sleep(4000);const status=await request('pair_status',id);
          if(status.status==='approved'){connected=true;break;}
          if(status.status==='rejected')throw Error('اتصال توسط صاحب گوشی رد شد');
        }
        if(!connected)throw Error('زمان تأیید اتصال پایان یافت');
        outcome=await request('send',id,rows,title);
      }
      alert('لیست '+outcome.count+' گیرنده برای گوشی '+id+' در سرور ثبت شد. تأیید دریافت پس از همگام‌سازی گوشی انجام می‌شود.');
    }catch(e){alert('خطای ارسال به اندروید: '+e.message);}
  };
})();
