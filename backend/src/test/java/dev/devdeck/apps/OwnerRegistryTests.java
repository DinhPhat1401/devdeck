package dev.devdeck.apps;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class OwnerRegistryTests {
 @TempDir Path directory;
 private RegisteredApp site(String id) { return new RegisteredApp(id,id,"globe",null,URI.create("https://example.org"),List.of(),false); }
 @Test void revisionRejectsStaleApprovalAndPreservesOtherDefinitions() throws Exception {
  var registry=new AppRegistry(new ObjectMapper(),directory.resolve("apps.json")); var first=registry.ownerView().revision();
  registry.approve(site("coding"),first); var second=registry.ownerView().revision();
  assertThrows(ResponseStatusException.class,()->registry.approve(site("meeting"),first));
  assertEquals(1,registry.list().size()); registry.approve(site("meeting"),second); assertEquals(2,registry.list().size());
  assertEquals(2,new AppRegistry(new ObjectMapper(),directory.resolve("apps.json")).list().size());
 }
 @Test void externalReplacementConflictsAndReloads() throws Exception {
  var path=directory.resolve("apps.json"); var mapper=new ObjectMapper(); var registry=new AppRegistry(mapper,path); var revision=registry.ownerView().revision();
  AppRegistry.writeAtomically(mapper,path,List.of(site("local")));
  assertThrows(ResponseStatusException.class,()->registry.approve(site("stale"),revision)); assertTrue(registry.find("local").isPresent()); assertTrue(registry.find("stale").isEmpty());
 }
 @Test void boundedArgumentsAndMissingApplicationsAreExplicit() {
  assertThrows(IllegalArgumentException.class,()->new RegisteredApp("bad","Bad","app",null,URI.create("https://example.org"),List.of("x"),true));
  var app=new RegisteredApp("missing","Missing","app",directory.resolve("missing.exe").toString(),null,List.of(),true);
  assertEquals("MISSING",app.summary().availability()); assertFalse(app.summary().enabled());
 }
}
