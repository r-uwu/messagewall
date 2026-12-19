document.querySelectorAll('form[data-async]').forEach(form => {
    form.addEventListener('submit', async event => {
        event.preventDefault();
        const button=form.querySelector('button[type=submit], button');
        const error=form.querySelector('[data-error]');
        button.disabled=true; error.hidden=true;
        try {
            const csrf=document.querySelector('meta[name=_csrf]').content;
            const header=document.querySelector('meta[name=_csrf_header]').content;
            const response=await fetch(form.action,{method:'POST',body:new FormData(form),headers:{[header]:csrf},credentials:'same-origin'});
            const data=await response.json().catch(()=>({message:'요청을 처리할 수 없습니다. 다시 접속해 주세요.'}));
            if(!response.ok) throw new Error(data.message);
            alert(data.message);
            window.location.assign(data.redirect);
        } catch(e) {error.textContent=e.message||'네트워크 오류';error.hidden=false;}
        finally {button.disabled=false;}
    });
});
