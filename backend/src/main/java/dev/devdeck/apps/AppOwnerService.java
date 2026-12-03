package dev.devdeck.apps;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Only owner-authenticated management calls this service. Controller DTOs never expose executable paths. */
@Service
@RequiredArgsConstructor
public class AppOwnerService {
    public record Definition(String id, String name, String icon, String executable, URI url, List<String> arguments, boolean enabled) {}
    public record Registry(String revision, List<Definition> applications) {}
    private final AppRegistry registry;
    public Registry read() {
        var view = registry.ownerView();
        return new Registry(view.revision(), view.applications().stream().map(a -> new Definition(a.id(), a.name(), a.icon(), a.executable(), a.url(), a.arguments(), a.enabled())).toList());
    }
    public Registry approve(Definition definition, String revision) throws IOException {
        registry.approve(new RegisteredApp(definition.id(), definition.name(), definition.icon(), definition.executable(), definition.url(), definition.arguments(), definition.enabled()), revision);
        return read();
    }
}
