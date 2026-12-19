package com.event.messagewall;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

@SpringBootTest(properties={
 "spring.datasource.url=jdbc:h2:mem:wall;MODE=MariaDB;DB_CLOSE_DELAY=-1",
 "spring.datasource.driver-class-name=org.h2.Driver",
 "spring.datasource.username=sa","spring.datasource.password=",
 "app.admin.password=local-test-admin-password"
})
@AutoConfigureMockMvc
class WallFlowTest {
 @Autowired WallService service;
 @Autowired MockMvc mvc;
 @Autowired JdbcTemplate db;
 @Test void eventFlow() throws Exception {
   mvc.perform(get("/wall")).andExpect(status().isOk());
   mvc.perform(get("/write")).andExpect(status().isOk());
   mvc.perform(get("/edit")).andExpect(status().isOk());
   mvc.perform(get("/admin")).andExpect(status().is3xxRedirection());
   mvc.perform(multipart("/write").param("payer","테스트").param("amount","10000").param("nickname","하레").param("content","응원").param("password","test-pass-123").param("consent","true")).andExpect(status().isForbidden());
   mvc.perform(multipart("/write").with(csrf().asHeader()).param("payer","테스트").param("amount","10000").param("nickname","하레").param("content","응원").param("password","test-pass-123").param("consent","true")).andExpect(status().isOk());
   long id=service.responses().get(0).card().id();
   long id2=service.submit("테스트",10000,"하레","두번째",null,"test-pass-123");
   long id3=service.submit("테스트",10000,"하레","비공개",null,"other-pass-123");
   var pixel=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB);
   var out=new java.io.ByteArrayOutputStream();
   javax.imageio.ImageIO.write(pixel,"png",out);
   var upload=new MockMultipartFile("image","test.png","image/png",out.toByteArray());
   mvc.perform(multipart("/write").file(upload).with(csrf().asHeader()).param("payer","이미지테스트").param("amount","5000").param("nickname","이미지").param("content","").param("password","image-pass-123").param("consent","true")).andExpect(status().isOk());
   long imageId=service.responses().get(0).card().id();
   mvc.perform(get("/images/"+imageId)).andExpect(status().isNotFound());
   mvc.perform(get("/images/"+imageId).with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
   assertEquals(0,service.approved().size());
   assertEquals(2,service.lookup("테스트",10000,"하레","test-pass-123").size());
   assertEquals(0,service.lookup("테스트",10000,"하레","wrong-pass-123").size());
   service.registerDeposit("테스트",10000);
   long deposit=service.deposits().get(0).id();
   service.approve(id,deposit);
   assertThrows(IllegalArgumentException.class,()->service.approve(id2,deposit));
   assertEquals(1,service.approved().size());
   assertEquals(10000,service.summary().amount());
   mvc.perform(get("/wall")).andExpect(content().string(org.hamcrest.Matchers.containsString("응원")));
   mvc.perform(get("/admin").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
   mvc.perform(multipart("/edit/"+id).with(csrf().asHeader()).param("nickname","하레").param("content","수정")).andExpect(status().isForbidden());
   var session=new MockHttpSession();
   mvc.perform(post("/edit/search").session(session).with(csrf()).param("payer","테스트").param("amount","10000").param("nickname","하레").param("password","test-pass-123")).andExpect(status().isOk());
   mvc.perform(multipart("/edit/"+id3).session(session).with(csrf().asHeader()).param("nickname","하레").param("content","악성수정")).andExpect(status().isForbidden());
   mvc.perform(multipart("/edit/"+id).session(session).with(csrf().asHeader()).param("nickname","하레").param("content","수정")).andExpect(status().isOk());
   assertEquals(0,service.approved().size());
   service.approve(id,deposit);
   service.closeAndPurge();
   assertTrue(service.closed());assertEquals(1,service.approved().size());
   assertEquals(10000,service.summary().amount());
   assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM response_private",Integer.class));
   assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM deposit",Integer.class));
   assertThrows(IllegalArgumentException.class,()->service.registerDeposit("테스트",100));
   mvc.perform(get("/wall")).andExpect(status().isOk());
 }
}
