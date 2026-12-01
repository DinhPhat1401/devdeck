package dev.devdeck.dashboard;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record DashboardLayout(int version, long revision, List<Workspace> workspaces) {
    record Workspace(String id, String name, List<Page> pages) {}
    record Page(String id, String name, List<Widget> widgets) {}
    record Widget(String id, String type, String title, String icon, String color, Integer width, Integer height,
                  String source, Integer refreshMs) {}

    static final Set<String> TYPES = Set.of("app", "website", "macro", "workspace", "cpu", "cpuTemperature", "gpu",
            "gpuTemperature", "gpuMemory", "ram", "disk", "network", "cpuFan", "gpuFan", "battery", "volume",
            "appVolume", "brightness", "performance", "media", "microphone", "process", "service", "clock",
            "connection", "latency");
    private static final Set<String> ICONS = Set.of("activity", "app", "clock", "command", "monitor", "volume", "wifi");

    DashboardLayout validated() {
        if ((version != 1 && version != 2) || revision < 0 || !within(workspaces, 1, 8)) throw invalid();
        var workspaceIds = new HashSet<String>();
        int count = 0;
        for (var workspace : workspaces) {
            if (workspace == null || !label(workspace.name(), 50) || !id(workspace.id(), workspaceIds)
                    || !within(workspace.pages(), 1, 8)) throw invalid();
            var pageIds = new HashSet<String>();
            for (var page : workspace.pages()) {
                if (page == null || !label(page.name(), 50) || !id(page.id(), pageIds) || !within(page.widgets(), 0, 24))
                    throw invalid();
                var ids = new HashSet<String>();
                for (var widget : page.widgets()) {
                    if (++count > 256 || widget == null || !id(widget.id(), ids) || widget.type() == null
                            || !TYPES.contains(widget.type()) || !label(widget.title(), 60)
                            || (widget.icon() != null && !ICONS.contains(widget.icon()))
                            || (widget.color() != null && !widget.color().matches("#[0-9a-fA-F]{6}"))
                            || (widget.source() != null && !widget.source().matches("[A-Za-z0-9_./:-]{1,160}"))
                            || !range(widget.width(), 1, 4, version == 1)
                            || !range(widget.height(), 1, 3, version == 1)
                            || !range(widget.refreshMs(), 1000, 30000, true)) throw invalid();
                }
            }
        }
        var normalized = workspaces.stream().map(w -> new Workspace(w.id(), w.name(), w.pages().stream().map(p ->
                new Page(p.id(), p.name(), p.widgets().stream().map(x -> new Widget(x.id(), x.type(), x.title(),
                        x.icon(), x.color(), x.width() == null ? 1 : x.width(), x.height() == null ? 1 : x.height(),
                        x.source(), x.refreshMs())).toList())).toList())).toList();
        return new DashboardLayout(2, revision, normalized);
    }

    private static boolean within(List<?> list, int min, int max) {
        return list != null && list.size() >= min && list.size() <= max;
    }

    private static boolean label(String value, int max) {
        return value != null && !value.isBlank() && value.length() <= max;
    }

    private static boolean id(String value, Set<String> used) {
        return value != null && value.matches("[a-z0-9][a-z0-9_-]{0,63}") && used.add(value);
    }

    private static boolean range(Integer value, int min, int max, boolean nullable) {
        return value == null ? nullable : value >= min && value <= max;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid dashboard layout");
    }
}
