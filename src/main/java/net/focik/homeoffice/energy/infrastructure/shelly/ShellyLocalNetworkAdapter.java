package net.focik.homeoffice.energy.infrastructure.shelly;

import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.energy.domain.model.DiscoveredChannel;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.MeterStatus;
import net.focik.homeoffice.energy.domain.model.MeterSupport;
import net.focik.homeoffice.energy.domain.port.secondary.MeterNetworkPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;

/**
 * Urządzenia Shelly Gen2+/Gen3 w sieci lokalnej, po HTTP bez hasła:
 * <ul>
 *   <li>{@code GET /shelly} - ID, MAC, model, generacja, {@code auth_en} (Gen1 odpowiada innym formatem, bez {@code gen});</li>
 *   <li>{@code GET /rpc/Shelly.GetStatus} - komponenty z pomiarem (z {@code apower}): {@code switch:N}, {@code pm1:N}
 *       (PM Mini, bez {@code output}), {@code light:N}...; {@code aenergy.total} w Wh;</li>
 *   <li>{@code GET /rpc/Shelly.GetConfig} - nazwa urządzenia ({@code sys.device.name}) i kanałów ({@code switch:0.name}).
 *       Nazwy nadane w aplikacji Shelly są tylko w chmurze - w urządzeniach zwykle jest {@code null}.</li>
 * </ul>
 * Działa tylko z instancji, która widzi sieć domową (Synology); z EC2 każdy adres po prostu nie odpowiada.
 */
@Slf4j
@Component
public class ShellyLocalNetworkAdapter implements MeterNetworkPort {

    /**
     * Komponent z numerem ({@code switch:0}, {@code pm1:0}, {@code light:2}, {@code cover:0}...). Kanałem pomiarowym
     * jest tylko taki, który ma {@code apower} - przekaźnik bez PM albo nieskalibrowany Plus RGBW PM go nie mają.
     */
    private static final Pattern METERING_COMPONENT = Pattern.compile("[a-z0-9]+:\\d+");

    private final ObjectMapper objectMapper;
    private final Duration timeout;
    private final int maxParallel;
    private final HttpClient httpClient;

    public ShellyLocalNetworkAdapter(ObjectMapper objectMapper,
                                     @Value("${energy.shelly.timeout-ms:1500}") long timeoutMs,
                                     @Value("${energy.shelly.scan-parallelism:64}") int maxParallel) {
        this.objectMapper = objectMapper;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.maxParallel = Math.max(1, maxParallel);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Optional<DiscoveredMeter> probe(String ip) {
        try {
            JsonNode info = get(ip, "/shelly");
            if (info == null || !info.isObject()) {
                return Optional.empty();
            }
            if (!info.has("gen")) {
                return gen1(ip, info);
            }
            String shellyId = text(info.get("id"));
            if (shellyId == null) {
                return Optional.empty();
            }
            String model = text(info.get("model"));
            String app = text(info.get("app"));
            int gen = info.get("gen").asInt();
            String mac = text(info.get("mac"));
            String firmware = text(info.get("ver"));
            if (info.path("auth_en").asBoolean(false)) {
                return Optional.of(new DiscoveredMeter(shellyId, ip, mac, model, app, gen, firmware, null,
                        MeterSupport.AUTH_REQUIRED, List.of(), null));
            }

            JsonNode status = get(ip, "/rpc/Shelly.GetStatus");
            JsonNode config = getQuietly(ip, "/rpc/Shelly.GetConfig");
            String name = config == null ? null : text(config.path("sys").path("device").get("name"));
            List<DiscoveredChannel> channels = status == null ? List.of() : channels(status, config);
            MeterSupport support = !channels.isEmpty() ? MeterSupport.SUPPORTED
                    : status != null && hasUncalibratedComponent(status) ? MeterSupport.NEEDS_CALIBRATION
                    : MeterSupport.NO_METERING;
            return Optional.of(new DiscoveredMeter(shellyId, ip, mac, model, app, gen, firmware, name, support, channels, null));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            // Brak odpowiedzi, odmowa połączenia, nie-JSON - pod tym adresem nie ma (dostępnego) urządzenia Shelly.
            log.debug("No Shelly at {}: {}", ip, e.toString());
            return Optional.empty();
        }
    }

    @Override
    public List<DiscoveredMeter> probeAll(List<String> ips) {
        Semaphore permits = new Semaphore(maxParallel);
        List<Future<Optional<DiscoveredMeter>>> futures = new ArrayList<>(ips.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (String ip : ips) {
                futures.add(executor.submit(() -> {
                    permits.acquire();
                    try {
                        return probe(ip);
                    } finally {
                        permits.release();
                    }
                }));
            }
            List<DiscoveredMeter> found = new ArrayList<>();
            for (Future<Optional<DiscoveredMeter>> future : futures) {
                try {
                    future.get().ifPresent(found::add);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.debug("Probe failed: {}", e.toString());
                }
            }
            found.sort(Comparator.comparing(DiscoveredMeter::ip));
            return found;
        }
    }

    @Override
    public Optional<MeterStatus> readStatus(String ip) {
        try {
            JsonNode status = get(ip, "/rpc/Shelly.GetStatus");
            if (status == null || !status.isObject()) {
                return Optional.empty();
            }
            Map<String, MeterStatus.ChannelReading> readings = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> entry : status.properties()) {
                JsonNode value = entry.getValue();
                if (METERING_COMPONENT.matcher(entry.getKey()).matches() && value.has("apower")) {
                    readings.put(entry.getKey(), new MeterStatus.ChannelReading(
                            number(value.get("apower")), number(value.path("aenergy").get("total")),
                            number(value.get("voltage")), number(value.get("current"))));
                }
            }
            JsonNode sys = status.path("sys");
            Double uptime = number(sys.get("uptime"));
            return Optional.of(new MeterStatus(text(sys.get("mac")), uptime == null ? null : uptime.longValue(), readings));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            log.debug("Shelly {} status failed: {}", ip, e.toString());
            return Optional.empty();
        }
    }

    @Override
    public Map<String, MeterStatus> readStatuses(Collection<String> ips) {
        Map<String, Future<Optional<MeterStatus>>> futures = new LinkedHashMap<>();
        Semaphore permits = new Semaphore(maxParallel);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (String ip : ips) {
                futures.putIfAbsent(ip, executor.submit(() -> {
                    permits.acquire();
                    try {
                        return readStatus(ip);
                    } finally {
                        permits.release();
                    }
                }));
            }
            Map<String, MeterStatus> result = new LinkedHashMap<>();
            for (Map.Entry<String, Future<Optional<MeterStatus>>> entry : futures.entrySet()) {
                try {
                    entry.getValue().get().ifPresent(status -> result.put(entry.getKey(), status));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.debug("Status of {} failed: {}", entry.getKey(), e.toString());
                }
            }
            return result;
        }
    }

    /** Komponent z pomiarem, który czeka na kalibrację ({@code "flags":["uncalibrated"]}, Plus RGBW PM). */
    private static boolean hasUncalibratedComponent(JsonNode status) {
        for (Map.Entry<String, JsonNode> entry : status.properties()) {
            if (METERING_COMPONENT.matcher(entry.getKey()).matches()) {
                for (JsonNode flag : entry.getValue().path("flags")) {
                    if ("uncalibrated".equals(text(flag))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Kanały z pomiarem mocy - komponenty z numerem, które mają {@code apower}. */
    private List<DiscoveredChannel> channels(JsonNode status, JsonNode config) {
        List<DiscoveredChannel> channels = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : status.properties()) {
            String component = entry.getKey();
            JsonNode value = entry.getValue();
            if (!METERING_COMPONENT.matcher(component).matches() || !value.has("apower")) {
                continue;
            }
            String channelName = config == null ? null : text(config.path(component).get("name"));
            Double power = number(value.get("apower"));
            Double energy = number(value.path("aenergy").get("total"));
            channels.add(new DiscoveredChannel(component, channelName, power, energy, null));
        }
        channels.sort(Comparator.comparing(DiscoveredChannel::component));
        return channels;
    }

    /** Gen1 ({@code {"type":"SHPLG-S","mac":"...","auth":false,"fw":"..."}}) - pokazujemy, ale nie obsługujemy. */
    private Optional<DiscoveredMeter> gen1(String ip, JsonNode info) {
        String mac = text(info.get("mac"));
        String type = text(info.get("type"));
        if (mac == null || type == null) {
            return Optional.empty();
        }
        return Optional.of(new DiscoveredMeter("gen1-" + mac.toLowerCase(), ip, mac, type, null, 1,
                text(info.get("fw")), null, MeterSupport.UNSUPPORTED_GEN1, List.of(), null));
    }

    private JsonNode get(String ip, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://" + ip + path))
                .timeout(timeout)
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            return null;
        }
        return objectMapper.readTree(response.body());
    }

    private JsonNode getQuietly(String ip, String path) throws InterruptedException {
        try {
            return get(ip, path);
        } catch (InterruptedException e) {
            throw e;
        } catch (Exception e) {
            log.debug("Shelly {} {} failed: {}", ip, path, e.toString());
            return null;
        }
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode() || node.isContainer()) {
            return null;
        }
        String value = node.asString().trim();
        return value.isEmpty() ? null : value;
    }

    private static Double number(JsonNode node) {
        return node != null && node.isNumber() ? node.asDouble() : null;
    }
}
