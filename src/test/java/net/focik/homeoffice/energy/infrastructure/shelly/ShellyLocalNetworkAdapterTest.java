package net.focik.homeoffice.energy.infrastructure.shelly;

import com.sun.net.httpserver.HttpServer;
import net.focik.homeoffice.energy.domain.model.DiscoveredChannel;
import net.focik.homeoffice.energy.domain.model.DiscoveredMeter;
import net.focik.homeoffice.energy.domain.model.MeterSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Odpowiedzi na wzór prawdziwych urządzeń z sieci domowej (Plug M Gen3, 2PM Gen3, Plus RGBW PM, Presence G4). */
@DisplayName("ShellyLocalNetworkAdapter - odczyt urządzeń Shelly po HTTP")
class ShellyLocalNetworkAdapterTest {

    private final List<HttpServer> servers = new ArrayList<>();
    private final ShellyLocalNetworkAdapter adapter = new ShellyLocalNetworkAdapter(JsonMapper.builder().build(), 1500, 8);

    @AfterEach
    void stop() {
        servers.forEach(s -> s.stop(0));
    }

    /** Serwer na localhost; zwraca "adres" w postaci host:port, który adapter wkleja do URL-a. */
    private String device(Map<String, String> responses) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = responses.get(exchange.getRequestURI().getPath());
            byte[] bytes = (body == null ? "not found" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body == null ? 404 : 200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        servers.add(server);
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    @DisplayName("Plug M Gen3: jeden kanał switch:0 z mocą i licznikiem, nazwa null z urządzenia")
    void plugGen3() throws IOException {
        String ip = device(Map.of(
                "/shelly", """
                        {"name":null,"id":"shellyplugmg3-90706955a404","mac":"90706955A404","slot":1,"model":"S3PL-30110EU","gen":3,
                         "fw_id":"20251209-070625/geeb7eab","ver":"1.8.99-plugmg3prod0","app":"PlugMG3","auth_en":false,"auth_domain":null}""",
                "/rpc/Shelly.GetStatus", """
                        {"ble":{},"cloud":{"connected":true},"switch:0":{"id":0,"source":"init","output":true,"apower":333.9,"voltage":231.6,
                         "freq":50.1,"current":1.498,"aenergy":{"total":374665.264,"by_minute":[5785.389,5372.147,5578.768],"minute_ts":1797004200},
                         "temperature":{"tC":51.4,"tF":124.6}},"sys":{"mac":"90706955A404"},"wifi":{"sta_ip":"192.168.1.176"}}""",
                "/rpc/Shelly.GetConfig", """
                        {"switch:0":{"id":0,"name":null},"sys":{"device":{"name":null,"mac":"90706955A404"}}}"""));

        Optional<DiscoveredMeter> result = adapter.probe(ip);

        assertThat(result).hasValueSatisfying(m -> {
            assertThat(m.shellyId()).isEqualTo("shellyplugmg3-90706955a404");
            assertThat(m.model()).isEqualTo("S3PL-30110EU");
            assertThat(m.gen()).isEqualTo(3);
            assertThat(m.firmware()).isEqualTo("1.8.99-plugmg3prod0");
            assertThat(m.name()).isNull();
            assertThat(m.support()).isEqualTo(MeterSupport.SUPPORTED);
            assertThat(m.channels()).singleElement().satisfies(ch -> {
                assertThat(ch.component()).isEqualTo("switch:0");
                assertThat(ch.powerW()).isEqualTo(333.9);
                assertThat(ch.energyTotalWh()).isEqualTo(374665.264);
            });
        });
    }

    @Test
    @DisplayName("2PM Gen3 i PM Mini: kilka kanałów, pm1 bez output; nazwy z konfiguracji, gdy są")
    void multiChannelAndPm1() throws IOException {
        String ip = device(Map.of(
                "/shelly", """
                        {"id":"shelly2pmg3-80b54e2e775c","mac":"80B54E2E775C","model":"S3SW-002P16EU","gen":3,"ver":"1.4.0","app":"S2PMG3","auth_en":false}""",
                "/rpc/Shelly.GetStatus", """
                        {"switch:1":{"id":1,"output":false,"apower":0.0,"aenergy":{"total":5.0}},
                         "switch:0":{"id":0,"output":true,"apower":6.0,"aenergy":{"total":10.0}},
                         "pm1:0":{"id":0,"voltage":230.1,"apower":2.5,"aenergy":{"total":1.5}},
                         "input:0":{"id":0,"state":false}}""",
                "/rpc/Shelly.GetConfig", """
                        {"switch:0":{"name":"Rolety salon"},"sys":{"device":{"name":"Rolety"}}}"""));

        DiscoveredMeter m = adapter.probe(ip).orElseThrow();

        assertThat(m.name()).isEqualTo("Rolety");
        assertThat(m.channels()).extracting(DiscoveredChannel::component).containsExactly("pm1:0", "switch:0", "switch:1");
        assertThat(m.channels()).extracting(DiscoveredChannel::name).containsExactly(null, "Rolety salon", null);
    }

    @Test
    @DisplayName("Plus RGBW PM bez kalibracji (light:N bez apower, flaga uncalibrated): wymaga kalibracji")
    void noMetering() throws IOException {
        String ip = device(Map.of(
                "/shelly", """
                        {"id":"shellyplusrgbwpm-08ad0a7ca204","mac":"08AD0A7CA204","model":"SNDC-0D4P10WW","gen":2,"app":"PlusRGBWPM","auth_en":false}""",
                "/rpc/Shelly.GetStatus", """
                        {"light:0":{"id":0,"output":false,"brightness":50,"voltage":24.0,"flags":["uncalibrated"]},"sys":{}}""",
                "/rpc/Shelly.GetConfig", "{}"));

        DiscoveredMeter m = adapter.probe(ip).orElseThrow();

        assertThat(m.support()).isEqualTo(MeterSupport.NEEDS_CALIBRATION);
        assertThat(m.channels()).isEmpty();
    }

    @Test
    @DisplayName("Presence (bez komponentów z pomiarem): brak pomiaru")
    void presence() throws IOException {
        String ip = device(Map.of(
                "/shelly", """
                        {"id":"shellypresence-e8f60a7b8674","model":"S4SN","gen":4,"app":"PresenceG4","auth_en":false}""",
                "/rpc/Shelly.GetStatus", """
                        {"presence":{"num_objects":0},"sys":{}}"""));

        assertThat(adapter.probe(ip)).hasValueSatisfying(m -> assertThat(m.support()).isEqualTo(MeterSupport.NO_METERING));
    }

    @Test
    @DisplayName("włączone hasło: nie pytamy o status, AUTH_REQUIRED")
    void authRequired() throws IOException {
        String ip = device(Map.of("/shelly", """
                {"id":"shelly1pmg3-dcb4d9cab784","mac":"DCB4D9CAB784","model":"S3SW-001P16EU","gen":3,"app":"S1PMG3","auth_en":true}"""));

        assertThat(adapter.probe(ip)).hasValueSatisfying(m -> assertThat(m.support()).isEqualTo(MeterSupport.AUTH_REQUIRED));
    }

    @Test
    @DisplayName("Gen1 rozpoznany, ale nieobsługiwany; inny serwer HTTP i brak odpowiedzi to pusty wynik")
    void gen1AndOthers() throws IOException {
        String gen1 = device(Map.of("/shelly", """
                {"type":"SHPLG-S","mac":"A8032ABE41FC","auth":false,"fw":"20230913-112003/v1.14.0-gcb84623"}"""));
        String router = device(Map.of("/shelly", "<html>router</html>"));

        assertThat(adapter.probe(gen1)).hasValueSatisfying(m -> {
            assertThat(m.support()).isEqualTo(MeterSupport.UNSUPPORTED_GEN1);
            assertThat(m.shellyId()).isEqualTo("gen1-a8032abe41fc");
        });
        assertThat(adapter.probe(router)).isEmpty();
        assertThat(adapter.probe("127.0.0.1:1")).isEmpty();
    }

    @Test
    @DisplayName("readStatus: MAC, czas pracy i liczniki kanałów z pomiarem")
    void readStatus() throws IOException {
        String ip = device(Map.of("/rpc/Shelly.GetStatus", """
                {"switch:0":{"apower":333.9,"aenergy":{"total":374665.264}},"input:0":{"state":false},
                 "sys":{"mac":"90706955A404","uptime":6595200}}"""));

        assertThat(adapter.readStatus(ip)).hasValueSatisfying(s -> {
            assertThat(s.mac()).isEqualTo("90706955A404");
            assertThat(s.uptimeSeconds()).isEqualTo(6595200L);
            assertThat(s.channels()).containsOnlyKeys("switch:0");
            assertThat(s.channels().get("switch:0").energyTotalWh()).isEqualTo(374665.264);
        });
        assertThat(adapter.readStatus("127.0.0.1:1")).isEmpty();
    }

    @Test
    @DisplayName("probeAll zwraca tylko adresy z urządzeniem Shelly")
    void probeAll() throws IOException {
        String plug = device(Map.of(
                "/shelly", """
                        {"id":"shellyplugmg3-1","model":"S3PL-30110EU","gen":3,"auth_en":false}""",
                "/rpc/Shelly.GetStatus", """
                        {"switch:0":{"apower":1.0,"aenergy":{"total":2.0}}}"""));

        List<DiscoveredMeter> found = adapter.probeAll(List.of(plug, "127.0.0.1:1"));

        assertThat(found).extracting(DiscoveredMeter::shellyId).containsExactly("shellyplugmg3-1");
    }
}
