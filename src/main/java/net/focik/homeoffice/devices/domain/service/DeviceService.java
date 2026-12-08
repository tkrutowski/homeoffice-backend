package net.focik.homeoffice.devices.domain.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.devices.domain.exception.DeviceCanNotBeDeletedException;
import net.focik.homeoffice.devices.domain.exception.DeviceNotFoundException;
import net.focik.homeoffice.devices.domain.model.Device;
import net.focik.homeoffice.devices.domain.model.DesktopComputer;
import net.focik.homeoffice.devices.domain.model.DeviceFile;
import net.focik.homeoffice.devices.domain.port.secondary.ComputerRepository;
import net.focik.homeoffice.devices.domain.port.secondary.DeviceRepository;
import net.focik.homeoffice.fileService.domain.port.primary.DeleteFileUseCase;
import net.focik.homeoffice.fileService.domain.port.primary.SaveFileUseCase;
import net.focik.homeoffice.utils.share.ActiveStatus;
import net.focik.homeoffice.utils.share.Module;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@AllArgsConstructor
public class DeviceService {
    private final DeviceRepository deviceRepository;
    private final SaveFileUseCase saveFileUseCase;
    private final ComputerRepository computerRepository;
    private final DeleteFileUseCase deleteFileUseCase;

    public List<Device> getDevices(ActiveStatus activeStatus) {
        List<Device> allDevices = deviceRepository.findAllDevices();
        if (activeStatus == ActiveStatus.ALL) {
            return allDevices;
        }
        return allDevices.stream()
                .filter(device -> device.getActiveStatus().equals(activeStatus))
                .toList();
    }

    public Device getDeviceById(int id) {
        return deviceRepository.findDeviceById(id).orElse(null);
    }

    public Device add(Device device) {
        log.debug("Adding device {}", device);
        if (StringUtils.isEmpty(device.getImageUrl())) {
            log.debug("No image url found for device {}", device);
        } else {
            log.debug("Image url found for device {}", device);
            device.setImageUrl(saveFileUseCase.downloadAndSaveImage(device.getImageUrl(), device.getName(), Module.DEVICE_IMAGES));
        }
        return deviceRepository.saveDevice(device);
    }

    public Device update(Device device) {
        log.debug("Updating device {}", device);

        if (StringUtils.isNotBlank(device.getImageUrl()) && !device.getImageUrl().contains("focik-home")) {
            device.setImageUrl(saveFileUseCase.downloadAndSaveImage(device.getImageUrl(), device.getName(), Module.DEVICE_IMAGES));
        }
        List<String> removedUrls = removedFileUrls(device);
        Device savedDevice = deviceRepository.saveDevice(device);
        log.debug("Updated device {}", savedDevice);
        deleteFromStorage(removedUrls);
        return savedDevice;
    }

    /** Adresy plików, które ta edycja odpina od urządzenia. Brak listy plików w żądaniu = niczego nie kasujemy. */
    private List<String> removedFileUrls(Device device) {
        if (device.getFiles() == null)
            return List.of();
        Set<Integer> kept = device.getFiles().stream().map(DeviceFile::getId).collect(Collectors.toSet());
        return deviceRepository.findDeviceById(device.getId())
                .map(existing -> existing.getFiles().stream()
                        .filter(file -> !kept.contains(file.getId()))
                        .map(DeviceFile::getUrl)
                        .filter(Objects::nonNull)
                        .toList())
                .orElse(List.of());
    }

    /**
     * Kasuje z S3 pliki, których po zapisie nic już nie używa (plik bywa też zdjęciem urządzenia).
     * Błąd magazynu nie cofa zapisu - zostaje wpis w logu.
     */
    private void deleteFromStorage(List<String> urls) {
        if (urls.isEmpty())
            return;
        Set<String> used = deviceRepository.findAllDevices().stream()
                .flatMap(d -> Stream.concat(Stream.of(d.getImageUrl()),
                        d.getFiles() == null ? Stream.<String>empty() : d.getFiles().stream().map(DeviceFile::getUrl)))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        String directory = Module.DEVICE_FILES.getDirectory();
        for (String url : urls) {
            if (used.contains(url) || !url.contains(directory))
                continue;
            try {
                // Klucz w S3 to nazwa z adresu (z dopiskiem UUID), nie oryginalna nazwa pliku.
                deleteFileUseCase.deleteFile(Module.DEVICE_FILES, url.substring(url.lastIndexOf('/') + 1));
            } catch (RuntimeException e) {
                log.warn("Could not delete removed device file from storage: {}", url, e);
            }
        }
    }

    public void deleteDevice(Integer idDevice) {
        long computersUsingDevice = computerRepository.findAllComputers().stream()
                .filter(computer -> computer instanceof DesktopComputer)
                .map(computer -> (DesktopComputer) computer)
                .filter(desktop -> isDeviceUsedInComputer(desktop, idDevice))
                .count();
        if (computersUsingDevice > 0) {
            log.warn("Device with ID {} cannot be deleted — used as a component in {} computer(s).", idDevice, computersUsingDevice);
            throw new DeviceCanNotBeDeletedException("komputer, w którym jest użyte jako podzespół. (" + computersUsingDevice + ")");
        }
        List<String> fileUrls = deviceRepository.findDeviceById(idDevice)
                .filter(device -> device.getFiles() != null)
                .map(device -> device.getFiles().stream().map(DeviceFile::getUrl).filter(Objects::nonNull).toList())
                .orElse(List.of());
        deviceRepository.deleteDevice(idDevice);
        deleteFromStorage(fileUrls);
    }

    private boolean isDeviceUsedInComputer(DesktopComputer desktop, Integer idDevice) {
        return Stream.of(
                        Stream.of(desktop.getProcessor(), desktop.getMotherboard(), desktop.getPower(),
                                        desktop.getKeyboard(), desktop.getMouse(), desktop.getComputerCase(), desktop.getSoundCard())
                                .filter(Objects::nonNull),
                        Stream.of(desktop.getRam(), desktop.getDisk(), desktop.getCooling(), desktop.getDisplay(),
                                        desktop.getGraphicCard(), desktop.getUsb())
                                .filter(Objects::nonNull)
                                .flatMap(List::stream)
                )
                .flatMap(stream -> stream)
                .anyMatch(device -> Objects.equals(device.getId(), idDevice));
    }

    public Device updateStatus(Integer idDevice, ActiveStatus status) {
        Optional<Device> deviceById = deviceRepository.findDeviceById(idDevice);
        if (deviceById.isPresent()) {
            deviceById.get().setActiveStatus(status);
            return deviceRepository.saveDevice(deviceById.get());
        }
        throw new DeviceNotFoundException(idDevice);
    }

    public List<Device> getDevicesByFirm(Integer idFirm) {
        return deviceRepository.findAllDevicesByFirm(idFirm);
    }
}
