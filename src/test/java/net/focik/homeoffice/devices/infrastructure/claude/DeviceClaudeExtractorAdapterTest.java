package net.focik.homeoffice.devices.infrastructure.claude;

import net.focik.homeoffice.devices.domain.parse.ParsedDevice;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeviceClaudeExtractorAdapterTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final DeviceClaudeExtractorAdapter adapter = new DeviceClaudeExtractorAdapter(mapper);

    @Test
    void normalizesDatesAndNumbers() {
        assertEquals("1799.00", DeviceClaudeExtractorAdapter.normalize("purchaseAmount", "1 799,00 zł"));
        assertEquals("2027-01-14", DeviceClaudeExtractorAdapter.normalize("warrantyEndDate", "2027-01-14"));
        assertNull(DeviceClaudeExtractorAdapter.normalize("purchaseDate", "14.01.2024"));
        assertNull(DeviceClaudeExtractorAdapter.normalize("warrantyMonths", "brak"));
    }

    @Test
    void readsLastTextBlockAndSkipsUnreadableValues() {
        String json = mapper.writeValueAsString(Map.of(
                "isDevice", true,
                "fields", List.of(
                        Map.of("field", "name", "value", "Monitor LG", "source", "faktura.pdf"),
                        Map.of("field", "purchaseDate", "value", "wczoraj", "source", "tekst")),
                "params", List.of(
                        Map.of("name", "Matryca", "value", "IPS", "source", "tekst"),
                        Map.of("name", "", "value", "x", "source", "tekst")),
                "notes", List.of()));
        String response = mapper.writeValueAsString(Map.of(
                "stop_reason", "end_turn",
                "content", List.of(Map.of("type", "thinking", "thinking", ""), Map.of("type", "text", "text", json))));

        ParsedDevice parsed = adapter.parseResponse(response);

        assertTrue(parsed.isDevice());
        assertEquals(List.of(new ParsedDevice.Field("name", "Monitor LG", "faktura.pdf")), parsed.fields());
        assertEquals(1, parsed.params().size());
    }
}
