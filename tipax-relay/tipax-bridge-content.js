/* Include in existing Tipax content scripts. Call tipaxSendToAndroid(rows) from the existing scan-complete button. */
(function(){
  function request(cmd,deviceId,rows,title){return new Promise((resolve,reject)=>{
    chrome.runtime.sendMessage({type:'TIPAX_ANDROID',cmd,deviceId,rows,title},r=>{
      if(chrome.runtime.lastError)return reject(Error(chrome.runtime.lastError.message));
      if(!r)return reject(Error('بدون پاسخ'));if(r.error)return reject(Error(r.error));resolve(r);
    });
  });}
  const sleep=ms=>new Promise(r=>setTimeout(r,ms));
  window.tipaxSendToAndroid=async function(rows,title='گیرندگان تیپاکس'){
    if(!Array.isArray(rows)||rows.length===0){alert('ابتدا لیست شماره‌ها را بازخوانی کن');return;}
    const known=await chrome.storage.local.get('tipaxApprovedPhones');
    const history=Object.keys(known.tipaxApprovedPhones||{});
    const id=prompt('شناسه ۸ رقمی گوشی مقصد را وارد کن.\nشناسه‌های قبلی: '+history.join('، '));
    if(id===null)return;
    if(!/^\d{8}$/.test(id.trim())){alert('شناسه ۸ رقمی معتبر وارد کن');return;}
    try {
      let outcome=await request('send',id.trim(),rows,title);
      if(outcome.status==='unpaired'){
        await request('pair',id.trim());
        alert('درخواست اتصال ثبت شد. روی گوشی مقصد، برنامه تیپاکس را باز و اتصال را تأیید کن.');
        let connected=false;
        for(let i=0;i<90;i++){
          await sleep(4000);let status=await request('pair_status',id.trim());
          if(status.status==='approved'){connected=true;break;}
          if(status.status==='rejected')throw Error('اتصال توسط صاحب گوشی رد شد');
        }
        if(!connected)throw Error('تأیید اتصال به‌موقع دریافت نشد');
        outcome=await request('send',id.trim(),rows,title);
      }
      alert('لیست '+outcome.count+' گیرنده در سرور برای شناسه '+id+' ثبت شد. دریافت در گوشی پس از همگام‌سازی تأیید می‌شود.');
    }catch(e){alert('خطای ارسال به اندروید: '+e.message);}
  };
})();
