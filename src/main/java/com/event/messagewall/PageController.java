package com.event.messagewall;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.util.*;
import java.time.Instant;

@Controller
public class PageController {
    private final WallService service;
    public PageController(WallService service){this.service=service;}
    private record EditGrant(Set<Long> ids,Instant expires) implements java.io.Serializable {}
    private boolean canEdit(HttpSession session,long id) {
        var grant=session==null?null:session.getAttribute("editGrant");
        return grant instanceof EditGrant g && g.expires().isAfter(Instant.now()) && g.ids().contains(id) && !service.closed();
    }
    private boolean isAdmin(Authentication auth) {
        return auth!=null&&auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN"));
    }

    @GetMapping({"/","/wall"}) public String wall(Model m) {
        m.addAttribute("summary",service.summary());
        m.addAttribute("cards",service.approved());return "wall";
    }
    @GetMapping("/write") public String write(Model m) {m.addAttribute("closed",service.closed());return "write";}
    @PostMapping(value="/write",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseBody
    public ResponseEntity<Map<String,String>> submit(@RequestParam String payer,@RequestParam long amount,
            @RequestParam String nickname,@RequestParam(defaultValue="") String content,
            @RequestParam(required=false) MultipartFile image,@RequestParam String password,
            @RequestParam(defaultValue="false") boolean consent) {
        try {
            if(!consent) throw new IllegalArgumentException("수집 및 공개 안내에 동의해 주세요.");
            service.submit(payer,amount,nickname,content,ImageCodec.read(image),password);
            return ResponseEntity.ok(Map.of("message","확인되었습니다. 관리자 검토 후 등록됩니다.","redirect","/wall"));
        } catch(IllegalArgumentException e){return bad(e.getMessage());}
    }
    @GetMapping("/edit") public String find(HttpSession session,Model m) {
        session.removeAttribute("editGrant");m.addAttribute("closed",service.closed());return "edit";
    }
    @PostMapping("/edit/search") public String lookup(@RequestParam String payer,@RequestParam long amount,
            @RequestParam String nickname,@RequestParam String password,HttpSession session,Model m) {
        session.removeAttribute("editGrant");
        Long last=(Long)session.getAttribute("lastLookup");
        long now=System.currentTimeMillis();
        m.addAttribute("closed",service.closed());
        if(last!=null&&now-last<1500){m.addAttribute("error","잠시 후 다시 시도하세요.");return "edit";}
        session.setAttribute("lastLookup",now);
        try {
            var cards=service.lookup(payer,amount,nickname,password);
            if(cards.isEmpty()){m.addAttribute("error","일치하는 응답이 없거나 수정 비밀번호가 올바르지 않습니다.");return "edit";}
            session.setAttribute("editGrant",new EditGrant(Set.copyOf(cards.stream().map(WallService.Card::id).toList()),Instant.now().plusSeconds(600)));
            m.addAttribute("cards",cards);return "edit";
        } catch(IllegalArgumentException e){m.addAttribute("error",e.getMessage());return "edit";}
    }
    @PostMapping(value="/edit/{id}",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseBody
    public ResponseEntity<Map<String,String>> update(@PathVariable long id,@RequestParam String nickname,
            @RequestParam(defaultValue="") String content,@RequestParam(required=false) MultipartFile image,
            @RequestParam(defaultValue="false") boolean removeImage,HttpSession session) {
        if(!canEdit(session,id)) return ResponseEntity.status(403).body(Map.of("message","수정 권한이 없습니다. 다시 조회하세요."));
        try {
            service.edit(id,nickname,content,ImageCodec.read(image),removeImage);
            return ResponseEntity.ok(Map.of("message","수정되었습니다. 관리자 검토 후 다시 등록됩니다.","redirect","/edit"));
        }catch(IllegalArgumentException e){return bad(e.getMessage());}
    }
    @GetMapping("/images/{id}") @ResponseBody
    public ResponseEntity<byte[]> image(@PathVariable long id,Authentication auth,HttpSession session) {
        var data=service.image(id,isAdmin(auth)||canEdit(session,id));
        if(data==null)return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG).body(data);
    }

    @GetMapping("/admin") public String admin(Model m) {
        m.addAttribute("summary",service.summary());m.addAttribute("responses",service.responses());
        m.addAttribute("deposits",service.deposits());return "admin";
    }
    @PostMapping("/admin/deposit") public String deposit(@RequestParam String payer,@RequestParam long amount,RedirectAttributes r) {
        return action(r,()->service.registerDeposit(payer,amount),"입금 내역 등록 완료");
    }
    @PostMapping("/admin/deposit/{id}/delete") public String deleteDeposit(@PathVariable long id,RedirectAttributes r) {
        return action(r,()->service.deleteDeposit(id),"입금 내역 삭제 완료");
    }
    @PostMapping("/admin/message/{id}/approve") public String approve(@PathVariable long id,@RequestParam long depositId,RedirectAttributes r) {
        return action(r,()->service.approve(id,depositId),"승인 완료");
    }
    @PostMapping("/admin/message/{id}/reject") public String reject(@PathVariable long id,RedirectAttributes r) {
        return action(r,()->service.reject(id),"반려 또는 게시 취소 완료");
    }
    @PostMapping("/admin/close") public String close(@RequestParam String confirm,RedirectAttributes r) {
        return action(r,()->{if(!"종료 및 파기".equals(confirm))throw new IllegalArgumentException("확인 문구를 입력하세요.");service.closeAndPurge();},"행사를 종료하고 운영 DB의 인증 정보를 삭제했습니다.");
    }
    private String action(RedirectAttributes r,Runnable fn,String ok) {
        try{fn.run();r.addFlashAttribute("notice",ok);}catch(IllegalArgumentException e){r.addFlashAttribute("error",e.getMessage());}
        return "redirect:/admin";
    }
    private static ResponseEntity<Map<String,String>> bad(String message) {
        return ResponseEntity.badRequest().body(Map.of("message",message));
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class) @ResponseBody
    public ResponseEntity<Map<String,String>> bigFile() {return ResponseEntity.status(413).body(Map.of("message","이미지는 3MB 이하만 가능합니다."));}
}
