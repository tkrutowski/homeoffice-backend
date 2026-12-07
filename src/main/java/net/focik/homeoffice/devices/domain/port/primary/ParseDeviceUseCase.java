package net.focik.homeoffice.devices.domain.port.primary;

import net.focik.homeoffice.devices.domain.parse.DeviceSourceDocument;
import net.focik.homeoffice.devices.domain.parse.ParsedDevice;

import java.util.List;

public interface ParseDeviceUseCase {
    ParsedDevice parseDevice(List<DeviceSourceDocument> documents, List<String> paramNames);
}
