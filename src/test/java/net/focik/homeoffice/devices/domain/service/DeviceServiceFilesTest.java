package net.focik.homeoffice.devices.domain.service;

import net.focik.homeoffice.devices.domain.model.Device;
import net.focik.homeoffice.devices.domain.model.DeviceFile;
import net.focik.homeoffice.devices.domain.port.secondary.ComputerRepository;
import net.focik.homeoffice.devices.domain.port.secondary.DeviceRepository;
import net.focik.homeoffice.fileService.domain.port.primary.DeleteFileUseCase;
import net.focik.homeoffice.fileService.domain.port.primary.SaveFileUseCase;
import net.focik.homeoffice.utils.share.Module;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class DeviceServiceFilesTest {

    private static final String BASE = "https://example.s3/homeoffice/devices/files/";

    private final DeviceRepository devices = mock(DeviceRepository.class);
    private final DeleteFileUseCase storage = mock(DeleteFileUseCase.class);
    private final DeviceService service =
            new DeviceService(devices, mock(SaveFileUseCase.class), mock(ComputerRepository.class), storage);

    private static DeviceFile file(int id, String name) {
        DeviceFile file = new DeviceFile();
        file.setId(id);
        file.setName(name + ".pdf");
        file.setUrl(BASE + name + "_uuid.pdf");
        return file;
    }

    private static Device device(String imageUrl, DeviceFile... files) {
        return Device.builder().id(1).imageUrl(imageUrl).files(List.of(files)).build();
    }

    @Test
    void deletesRemovedFileByKeyFromUrlButKeepsOneUsedAsImage() {
        DeviceFile invoice = file(1, "faktura");
        DeviceFile photo = file(2, "foto");
        // Zdjęcie urządzenia wskazuje na usuwany plik „foto”.
        Device after = device(null);
        after.setImageUrl(photo.getUrl().replace("example", "focik-home"));
        photo.setUrl(after.getImageUrl());
        when(devices.findDeviceById(1)).thenReturn(Optional.of(device(photo.getUrl(), invoice, photo)));
        when(devices.saveDevice(after)).thenReturn(after);
        when(devices.findAllDevices()).thenReturn(List.of(after));

        service.update(after);

        verify(storage).deleteFile(Module.DEVICE_FILES, "faktura_uuid.pdf");
        verifyNoMoreInteractions(storage);
    }

    @Test
    void deletingDeviceRemovesItsFilesFromStorage() {
        when(devices.findDeviceById(1)).thenReturn(Optional.of(device(null, file(1, "faktura"), file(2, "gwarancja"))));
        when(devices.findAllDevices()).thenReturn(List.of());

        service.deleteDevice(1);

        verify(devices).deleteDevice(1);
        verify(storage).deleteFile(Module.DEVICE_FILES, "faktura_uuid.pdf");
        verify(storage).deleteFile(Module.DEVICE_FILES, "gwarancja_uuid.pdf");
        verifyNoMoreInteractions(storage);
    }
}
