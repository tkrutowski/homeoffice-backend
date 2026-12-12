package net.focik.homeoffice.energy.infrastructure.mapper;

import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.infrastructure.dto.MeterChannelDbDto;
import net.focik.homeoffice.energy.infrastructure.dto.PowerMeterDbDto;
import net.focik.homeoffice.energy.infrastructure.dto.RoomDbDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Ręczne mapowanie domena <-> encje JPA (bez ModelMappera w trybie STRICT). */
@Component
public class JpaEnergyMapper {

    public RoomDbDto toDto(Room room) {
        return RoomDbDto.builder()
                .id(room.getId())
                .name(room.getName())
                .color(room.getColor())
                .sortOrder(room.getSortOrder())
                .build();
    }

    public Room toDomain(RoomDbDto dto) {
        return Room.builder()
                .id(dto.getId())
                .name(dto.getName())
                .color(dto.getColor())
                .sortOrder(dto.getSortOrder())
                .build();
    }

    public PowerMeterDbDto toDto(PowerMeter meter) {
        return PowerMeterDbDto.builder()
                .id(meter.getId())
                .shellyId(meter.getShellyId())
                .model(meter.getModel())
                .app(meter.getApp())
                .gen(meter.getGen())
                .mac(meter.getMac())
                .ip(meter.getIp())
                .firmware(meter.getFirmware())
                .lastSeenAt(meter.getLastSeenAt())
                .build();
    }

    public PowerMeter toDomain(PowerMeterDbDto dto) {
        return PowerMeter.builder()
                .id(dto.getId())
                .shellyId(dto.getShellyId())
                .model(dto.getModel())
                .app(dto.getApp())
                .gen(dto.getGen())
                .mac(dto.getMac())
                .ip(dto.getIp())
                .firmware(dto.getFirmware())
                .lastSeenAt(dto.getLastSeenAt())
                .build();
    }

    public MeterChannelDbDto toDto(MeterChannel channel, PowerMeterDbDto powerMeter) {
        return MeterChannelDbDto.builder()
                .id(channel.getId())
                .powerMeter(powerMeter)
                .component(channel.getComponent())
                .name(channel.getName())
                .idRoom(channel.getIdRoom())
                .idDevice(channel.getIdDevice())
                .active(channel.isActive())
                .workingThresholdW(channel.getWorkingThresholdW())
                .trackCycles(channel.isTrackCycles())
                .lastEnergyTotalWh(channel.getLastEnergyTotalWh() == null ? null : BigDecimal.valueOf(channel.getLastEnergyTotalWh()))
                .lastReadingEpoch(channel.getLastReadingEpoch())
                .build();
    }

    public MeterChannel toDomain(MeterChannelDbDto dto) {
        return MeterChannel.builder()
                .id(dto.getId())
                .powerMeter(toDomain(dto.getPowerMeter()))
                .component(dto.getComponent())
                .name(dto.getName())
                .idRoom(dto.getIdRoom())
                .idDevice(dto.getIdDevice())
                .active(dto.isActive())
                .workingThresholdW(dto.getWorkingThresholdW())
                .trackCycles(dto.isTrackCycles())
                .lastEnergyTotalWh(dto.getLastEnergyTotalWh() == null ? null : dto.getLastEnergyTotalWh().doubleValue())
                .lastReadingEpoch(dto.getLastReadingEpoch())
                .build();
    }
}
