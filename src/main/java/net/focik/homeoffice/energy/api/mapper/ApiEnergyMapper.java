package net.focik.homeoffice.energy.api.mapper;

import net.focik.homeoffice.energy.api.dto.MeterChannelDto;
import net.focik.homeoffice.energy.api.dto.PowerMeterDto;
import net.focik.homeoffice.energy.api.dto.RoomDto;
import net.focik.homeoffice.energy.domain.model.MeterChannel;
import net.focik.homeoffice.energy.domain.model.PowerMeter;
import net.focik.homeoffice.energy.domain.model.Room;
import net.focik.homeoffice.energy.domain.model.RoomOverview;
import org.springframework.stereotype.Component;

@Component
public class ApiEnergyMapper {

    public RoomDto toDto(RoomOverview overview) {
        Room room = overview.room();
        return new RoomDto(room.getId(), room.getName(), room.getColor(), room.getSortOrder(), overview.channelCount());
    }

    public RoomDto toDto(Room room) {
        return new RoomDto(room.getId(), room.getName(), room.getColor(), room.getSortOrder(), null);
    }

    public Room toDomain(RoomDto dto, Integer id) {
        return Room.builder().id(id).name(dto.name()).color(dto.color()).sortOrder(dto.sortOrder()).build();
    }

    public MeterChannelDto toDto(MeterChannel channel) {
        return new MeterChannelDto(channel.getId(), channel.getName(), channel.getComponent(), channel.getIdRoom(),
                channel.getIdDevice(), channel.isActive(), channel.getWorkingThresholdW(), channel.isTrackCycles(),
                toDto(channel.getPowerMeter()));
    }

    /** Zmiany kanału; {@code active} / {@code trackCycles} == {@code null} = zostaje jak w {@code current}. */
    public MeterChannel toDomain(MeterChannelDto dto, MeterChannel current) {
        return current.toBuilder()
                .name(dto.name())
                .idRoom(dto.idRoom())
                .idDevice(dto.idDevice())
                .active(dto.active() == null ? current.isActive() : dto.active())
                .workingThresholdW(dto.workingThresholdW())
                .trackCycles(dto.trackCycles() == null ? current.isTrackCycles() : dto.trackCycles())
                .build();
    }

    private PowerMeterDto toDto(PowerMeter meter) {
        if (meter == null) {
            return null;
        }
        return new PowerMeterDto(meter.getId(), meter.getShellyId(), meter.getModel(), meter.getApp(), meter.getGen(),
                meter.getMac(), meter.getIp(), meter.getFirmware(), meter.getLastSeenAt());
    }
}
