document.querySelector('#fullscreen')?.addEventListener('click',async()=>{
    try { if(document.fullscreenElement) await document.exitFullscreen(); else await document.documentElement.requestFullscreen(); } catch(e) { alert('이 브라우저에서는 전체 화면을 지원하지 않습니다.'); }
});
