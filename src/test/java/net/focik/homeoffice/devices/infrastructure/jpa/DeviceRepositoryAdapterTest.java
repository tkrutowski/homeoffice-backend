package net.focik.homeoffice.devices.infrastructure.jpa;

import net.focik.homeoffice.devices.domain.model.Device;
import net.focik.homeoffice.devices.infrastructure.dto.DeviceDbDto;
import net.focik.homeoffice.devices.infrastructure.mapper.JpaDeviceMapper;
import net.focik.homeoffice.fileService.infrastructure.dto.FileInfoDbDto;
import net.focik.homeoffice.fileService.infrastructure.jpa.FileDtoRepository;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.*;

class DeviceRepositoryAdapterTest {

    private final DeviceDtoRepository devices = mock(DeviceDtoRepository.class);
    private final FileDtoRepository files = mock(FileDtoRepository.class);
    private final JpaDeviceMapper mapper = mock(JpaDeviceMapper.class);
    private final DeviceRepositoryAdapter adapter = new DeviceRepositoryAdapter(devices, files, mapper);

    private static FileInfoDbDto file(Integer id) {
        return FileInfoDbDto.builder().id(id).build();
    }

    private static DeviceDbDto device(FileInfoDbDto... list) {
        DeviceDbDto dto = new DeviceDbDto();
        dto.setId(153);
        dto.setFiles(new HashSet<>(Set.of(list)));
        return dto;
    }

    /** Jeden plik usunięty, jeden zostaje i jeden nowy (bez id) w tym samym zapisie. */
    @Test
    void removesAndAddsFilesInOneSave() {
        Device domain = mock(Device.class);
        when(mapper.toDto(domain)).thenReturn(device(file(1), file(null)));
        when(devices.findById(153)).thenReturn(Optional.of(device(file(1), file(2))));
        when(files.save(any())).thenAnswer(call -> call.getArgument(0));

        adapter.saveDevice(domain);

        verify(files).deleteById(2);
        verify(files, never()).deleteById(1);
    }
}
