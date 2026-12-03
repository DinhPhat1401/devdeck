package dev.devdeck.connection;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
@SpringBootTest(properties={"server.port=10000","devdeck.production=true","DEVDECK_OPERATOR_TOKEN=isolated-phase101-owner-not-a-real-credential"})
@AutoConfigureMockMvc
class SecurityBoundaryAuditTests {
 static final String OWNER="Bearer isolated-phase101-owner-not-a-real-credential";
 @Autowired MockMvc mvc; @Autowired ObjectMapper mapper; @Autowired DeviceCredentialStore devices; @Autowired PairingService pairing;
 @MockitoBean dev.devdeck.control.WindowsAgentClient agent;
 @DynamicPropertySource static void paths(DynamicPropertyRegistry r)throws Exception { var root=Files.createTempDirectory("devdeck-independent-audit-"); for(String key:List.of("devices","server-id","pairing-state","apps","macro-state","dashboard","workspaces","processes","process-ownership","lan-policy"))r.add("devdeck."+key+"-file",()->root.resolve(key+".json").toString());r.add("devdeck.device-token",()->""); }
 static org.springframework.test.web.servlet.request.RequestPostProcessor tls(){return r->{r.setSecure(true);r.setLocalPort(18444);r.setLocalAddr("127.0.0.1");r.setRemoteAddr("127.0.0.1");return r;};}
 static org.springframework.test.web.servlet.request.RequestPostProcessor owner(){return r->{r.setSecure(false);r.setLocalPort(10000);r.setLocalAddr("127.0.0.1");r.setRemoteAddr("127.0.0.1");return r;};}
 @Test void missingAndInvalidAuthenticationNeverReachWrites()throws Exception {
  for(String token:List.of("","Bearer invalid-audit-token")) {
   for(String path:List.of("system/info","system/metrics","system/capability-registry","system/events","apps","processes","macros")) mvc.perform(get("/api/v1/"+path).with(tls()).header("Authorization",token)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.success").value(false));
   for(String path:List.of("macros/unknown/execute","processes/unknown/start","apps/unknown/launch","media/next"))mvc.perform(post("/api/v1/"+path).with(tls()).header("Authorization",token).header("Idempotency-Key",UUID.randomUUID())).andExpect(status().isUnauthorized());
  }
  verify(agent,never()).mediaCommand(anyString()); verify(agent,never()).volume(any()); verify(agent,never()).profile(any());
 }
 @Test void permissionsDowngradeRefreshAndRevocationAreEnforced()throws Exception {
  for(var profile:PermissionProfile.values()) {
   var grant=devices.issue("Independent role audit",profile); String auth="Bearer "+grant.token();
   mvc.perform(get("/api/v1/system/capability-registry").with(tls()).header("Authorization",auth)).andExpect(status().isOk());
   mvc.perform(get("/api/v1/local/applications").with(owner()).header("Authorization",auth)).andExpect(status().isForbidden());
   if(profile!=PermissionProfile.FULL_CONTROL)mvc.perform(post("/api/v1/macros/unknown/execute").with(tls()).header("Authorization",auth).header("Idempotency-Key",UUID.randomUUID())).andExpect(status().isForbidden());
   devices.setProfile(grant.id(),PermissionProfile.MONITOR_ONLY);
   mvc.perform(get("/api/v1/connection/health").with(tls()).header("Authorization",auth)).andExpect(status().isUnauthorized());
   var renewed=devices.refresh(grant.id(),grant.refreshToken()); assertEquals(PermissionProfile.MONITOR_ONLY,renewed.profile());
   mvc.perform(get("/api/v1/audio").with(tls()).header("Authorization","Bearer "+renewed.token())).andExpect(status().isForbidden());
   devices.revoke(grant.id());mvc.perform(get("/api/v1/system/events").with(tls()).header("Authorization","Bearer "+renewed.token())).andExpect(status().isUnauthorized());
  }
 }
 @Test void browserOriginAndOwnerListenerCannotBeForged()throws Exception {
  var browser=devices.issueBrowser();String token="Bearer "+browser.token();
  mvc.perform(get("/api/v1/system/capability-registry").with(owner()).header("Authorization",token)).andExpect(status().isOk());
  mvc.perform(get("/api/v1/system/info").with(tls()).header("Authorization",token)).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/system/info").with(owner()).header("Authorization",token).header("Sec-Fetch-Site","cross-site")).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/local/applications").with(tls()).header("Authorization",OWNER)).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/local/applications").with(owner()).header("Authorization",OWNER).header("Origin","null")).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/system/info").with(owner()).cookie(new jakarta.servlet.http.Cookie("token",browser.token()))).andExpect(status().isUnauthorized());devices.revoke(browser.id());
 }
 @Test void expiredAccessAndRefreshReplayAreRejected()throws Exception {
  var grant=devices.issue("Expiry audit",PermissionProfile.MONITOR_ONLY);var renewed=devices.refresh(grant.id(),grant.refreshToken());
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->devices.refresh(grant.id(),grant.refreshToken()));
  devices.clock(Clock.offset(Clock.systemUTC(),Duration.ofMinutes(6)));
  try {mvc.perform(get("/api/v1/system/events").with(tls()).header("Authorization","Bearer "+renewed.token())).andExpect(status().isUnauthorized());}finally{devices.clock(Clock.systemUTC());devices.revoke(grant.id());}
 }
 @Test void pairingNeedsFreshOwnerActionAndRejectedRequestsIssueNothing()throws Exception {
  pairing.cancel();assertFalse(pairing.available());int before=devices.list().size();var unique=new HashSet<String>();for(int i=0;i<25;i++){var invitation=pairing.invite();assertEquals(43,invitation.code().length());unique.add(invitation.code());}assertEquals(25,unique.size());
  var invite=pairing.invite();var request=pairing.begin(invite.sessionId(),invite.code(),"Isolated audit",PermissionProfile.FULL_CONTROL,"audit-isolated");
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->pairing.begin(invite.sessionId(),invite.code(),"Replay",PermissionProfile.FULL_CONTROL,"audit-isolated"));
  assertEquals("PENDING",((Map<?,?>)pairing.claim(request.requestId(),request.ticket(),"audit-isolated")).get("state"));
  pairing.decide(request.requestId(),false,PermissionProfile.MONITOR_ONLY);
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->pairing.claim(request.requestId(),request.ticket(),"audit-isolated"));assertEquals(before,devices.list().size());pairing.cancel();
 }
}
