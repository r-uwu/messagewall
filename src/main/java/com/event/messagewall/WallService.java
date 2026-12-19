package com.event.messagewall;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Statement;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class WallService {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    public WallService(JdbcTemplate db, PasswordEncoder encoder) {this.db=db;this.encoder=encoder;}

    public record Card(long id,String nickname,String content,long amount,String status,
                       boolean hasImage,Long depositId,LocalDateTime createdAt) {}
    public record Response(Card card,String payer,long claimedAmount) {}
    public record Deposit(long id,String payer,long amount,boolean used,LocalDateTime createdAt) {}
    public record Summary(long people,long amount,boolean closed) {}
    private record Candidate(long id,String hash) {}

    private static final String CARD_COLS="m.id,m.nickname,m.content,m.amount,m.status,CASE WHEN m.image_data IS NULL THEN FALSE ELSE TRUE END AS has_image,m.deposit_id,m.created_at";
    private static final RowMapper<Card> CARD=(rs,n)->new Card(rs.getLong("id"),rs.getString("nickname"),rs.getString("content"),rs.getLong("amount"),rs.getString("status"),rs.getBoolean("has_image"),rs.getObject("deposit_id",Long.class),rs.getTimestamp("created_at").toLocalDateTime());
    private static final RowMapper<Deposit> DEP=(rs,n)->new Deposit(rs.getLong("id"),rs.getString("payer"),rs.getLong("amount"),rs.getBoolean("used"),rs.getTimestamp("created_at").toLocalDateTime());

    public boolean closed() { return Boolean.TRUE.equals(db.queryForObject("SELECT is_closed FROM event_state WHERE id=1",Boolean.class)); }
    private void lockOpen() {
        if (Boolean.TRUE.equals(db.queryForObject("SELECT is_closed FROM event_state WHERE id=1 FOR UPDATE",Boolean.class)))
            throw new IllegalArgumentException("종료된 행사입니다.");
    }
    private static String required(String value,int max,String label) {
        String v=value==null?"":value.strip();
        if(v.isEmpty()||v.length()>max) throw new IllegalArgumentException(label+" 입력을 확인해 주세요.");
        return v;
    }
    private static String content(String value,boolean hasImage) {
        String v=value==null?"":value.strip();
        if(v.length()>1000 || (v.isEmpty()&&!hasImage)) throw new IllegalArgumentException("텍스트(최대 1000자) 또는 이미지를 입력해 주세요.");
        return v;
    }
    private static long amount(long v) {
        if(v<1||v>100_000_000) throw new IllegalArgumentException("금액을 확인해 주세요.");
        return v;
    }
    private static String password(String value) {
        if(value==null||value.length()<10||value.getBytes(StandardCharsets.UTF_8).length>72)
            throw new IllegalArgumentException("수정 비밀번호는 10자 이상, UTF-8 72바이트 이하입니다.");
        return value;
    }

    @Transactional
    public long submit(String payer,long amount,String nickname,String text,byte[] image,String password) {
        payer=required(payer,100,"입금자명"); nickname=required(nickname,30,"닉네임");
        amount=amount(amount); text=content(text,image!=null);
        var hash=encoder.encode(password(password));
        lockOpen();
        var key=new GeneratedKeyHolder();
        final String nick=nickname, body=text; final long won=amount;
        db.update(c->{var p=c.prepareStatement("INSERT INTO wall_message(nickname,content,amount,image_data,status) VALUES(?,?,?,?,'PENDING')",Statement.RETURN_GENERATED_KEYS);
            p.setString(1,nick);p.setString(2,body);p.setLong(3,won);p.setBytes(4,image);return p;},key);
        long id=Objects.requireNonNull(key.getKey()).longValue();
        db.update("INSERT INTO response_private(message_id,payer,amount,edit_hash) VALUES(?,?,?,?)",id,payer,amount,hash);
        return id;
    }
    public List<Card> approved() {return db.query("SELECT "+CARD_COLS+" FROM wall_message m WHERE m.status='APPROVED' ORDER BY m.id DESC",CARD);}
    public List<Response> responses() {
        return db.query("SELECT "+CARD_COLS+",p.payer,p.amount AS claimed_amount FROM wall_message m LEFT JOIN response_private p ON p.message_id=m.id ORDER BY m.id DESC",
            (rs,n)->new Response(CARD.mapRow(rs,n),rs.getString("payer"),rs.getLong("claimed_amount")));
    }
    public List<Deposit> deposits() {
        return db.query("SELECT d.*,CASE WHEN m.id IS NULL THEN FALSE ELSE TRUE END AS used FROM deposit d LEFT JOIN wall_message m ON m.deposit_id=d.id ORDER BY d.id DESC",DEP);
    }
    @Transactional public void registerDeposit(String payer,long amount) {
        lockOpen(); db.update("INSERT INTO deposit(payer,amount) VALUES(?,?)",required(payer,100,"입금자명"),amount(amount));
    }
    @Transactional public void deleteDeposit(long id) {
        lockOpen();
        int count=db.update("DELETE FROM deposit WHERE id=? AND NOT EXISTS(SELECT 1 FROM wall_message WHERE deposit_id=?)",id,id);
        if(count!=1) throw new IllegalArgumentException("이미 메시지와 연결되었거나 없는 입금입니다.");
    }
    @Transactional public void approve(long messageId,long depositId) {
        lockOpen();
        var rows=db.query("SELECT p.payer,p.amount,m.deposit_id FROM response_private p JOIN wall_message m ON m.id=p.message_id WHERE m.id=?",
            (rs,n)->new Object[]{rs.getString(1),rs.getLong(2),rs.getObject(3,Long.class)},messageId);
        if(rows.isEmpty()) throw new IllegalArgumentException("해당 응답이 없습니다.");
        var r=rows.get(0);
        if(r[2]!=null && !Objects.equals(r[2],depositId)) throw new IllegalArgumentException("이미 다른 입금과 연결되었습니다.");
        Integer matches=db.queryForObject("SELECT COUNT(*) FROM deposit d WHERE d.id=? AND d.payer=? AND d.amount=? AND NOT EXISTS(SELECT 1 FROM wall_message m WHERE m.deposit_id=d.id AND m.id<>?)",Integer.class,depositId,r[0],r[1],messageId);
        if(matches==null||matches!=1) throw new IllegalArgumentException("일치하는 미사용 입금 내역을 선택하세요.");
        db.update("UPDATE wall_message SET status='APPROVED',deposit_id=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",depositId,messageId);
    }
    @Transactional public void reject(long id) {
        lockOpen();
        db.update("UPDATE wall_message SET status='REJECTED', deposit_id=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=?",id);
    }
    public List<Card> lookup(String payer,long amount,String nickname,String password) {
        if(closed()) return List.of();
        payer=required(payer,100,"입금자명");nickname=required(nickname,30,"닉네임");amount=amount(amount); password=password(password);
        var rows=db.query("SELECT m.id,p.edit_hash FROM wall_message m JOIN response_private p ON p.message_id=m.id WHERE p.payer=? AND p.amount=? AND m.nickname=? ORDER BY m.id DESC",
            (rs,n)->new Candidate(rs.getLong(1),rs.getString(2)),payer,amount,nickname);
        var result=new ArrayList<Card>();
        for(var r:rows) if(encoder.matches(password,r.hash())) card(r.id()).ifPresent(result::add);
        return result;
    }
    public Optional<Card> card(long id) {
        return db.query("SELECT "+CARD_COLS+" FROM wall_message m WHERE m.id=?",CARD,id).stream().findFirst();
    }
    @Transactional public void edit(long id,String nickname,String text,byte[] newImage,boolean remove) {
        lockOpen();
        var card=card(id).orElseThrow(()->new IllegalArgumentException("응답이 없습니다."));
        nickname=required(nickname,30,"닉네임");
        boolean keep=newImage==null&&!remove;
        text=content(text,newImage!=null||(keep&&card.hasImage()));
        if(keep) db.update("UPDATE wall_message SET nickname=?,content=?,status='PENDING',updated_at=CURRENT_TIMESTAMP WHERE id=?",nickname,text,id);
        else db.update("UPDATE wall_message SET nickname=?,content=?,image_data=?,status='PENDING',updated_at=CURRENT_TIMESTAMP WHERE id=?",nickname,text,newImage,id);
    }
    public byte[] image(long id,boolean privileged) {
        var rows=db.query("SELECT image_data FROM wall_message WHERE id=? AND (status='APPROVED' OR ?=TRUE)",(rs,n)->rs.getBytes(1),id,privileged);
        return rows.isEmpty()?null:rows.get(0);
    }
    public Summary summary() {
        var finalSummary=db.queryForObject("SELECT is_closed,final_people,final_amount FROM event_state WHERE id=1",(rs,n)->new Summary(rs.getLong(2),rs.getLong(3),rs.getBoolean(1)));
        if(finalSummary.closed()) return finalSummary;
        return db.queryForObject("SELECT COUNT(DISTINCT payer),COALESCE(SUM(amount),0) FROM deposit",(rs,n)->new Summary(rs.getLong(1),rs.getLong(2),false));
    }
    @Transactional public void closeAndPurge() {
        lockOpen();
        var s=summary();
        db.update("UPDATE event_state SET is_closed=TRUE,final_people=?,final_amount=? WHERE id=1",s.people(),s.amount());
        db.update("DELETE FROM wall_message WHERE status<>'APPROVED'");
        db.update("DELETE FROM response_private");
        db.update("UPDATE wall_message SET deposit_id=NULL");
        db.update("DELETE FROM deposit");
    }
}
