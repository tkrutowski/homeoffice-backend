package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.model.HourlyEnergy;

import java.util.ArrayList;
import java.util.List;

/** Rozkład energii z odcinka czasu na pełne godziny (UTC) proporcjonalnie do czasu w każdej z nich. */
final class EnergySplitter {

    static final long HOUR = 3600;

    private EnergySplitter() {
    }

    static List<HourlyEnergy> split(Integer idMeterChannel, long fromEpoch, long toEpoch, double energyWh, boolean estimated) {
        List<HourlyEnergy> result = new ArrayList<>();
        if (toEpoch <= fromEpoch || energyWh <= 0) {
            return result;
        }
        double total = toEpoch - fromEpoch;
        long hour = Math.floorDiv(fromEpoch, HOUR) * HOUR;
        double assigned = 0;
        while (hour < toEpoch) {
            long start = Math.max(hour, fromEpoch);
            long end = Math.min(hour + HOUR, toEpoch);
            boolean last = hour + HOUR >= toEpoch;
            // Ostatnia godzina dostaje resztę, żeby suma po zaokrągleniach była dokładnie równa energyWh.
            double part = last ? energyWh - assigned : round(energyWh * (end - start) / total);
            assigned += part;
            if (part > 0) {
                result.add(new HourlyEnergy(idMeterChannel, hour, round(part), estimated));
            }
            hour += HOUR;
        }
        return result;
    }

    static double round(double wh) {
        return Math.round(wh * 1000.0) / 1000.0;
    }
}
