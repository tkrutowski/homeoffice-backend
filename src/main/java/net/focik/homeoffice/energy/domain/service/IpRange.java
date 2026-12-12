package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Adresy IPv4 do skanowania sieci domowej. Dozwolone są tylko sieci prywatne (10.x, 172.16-31.x,
 * 192.168.x) - backend nie może posłużyć do odpytywania dowolnych hostów w internecie - i najwyżej
 * /22 (1022 adresy), żeby skan trwał sekundy, nie minuty.
 */
final class IpRange {

    static final int MIN_PREFIX = 22;
    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");

    private IpRange() {
    }

    /** Adresy hostów w zakresie CIDR (bez adresu sieci i rozgłoszeniowego dla prefiksów do /30). */
    static List<String> hosts(String cidr) {
        String value = cidr == null ? "" : cidr.trim();
        int slash = value.indexOf('/');
        if (slash < 0 || !IPV4.matcher(value.substring(0, slash)).matches() || !value.substring(slash + 1).matches("\\d{1,2}")) {
            throw new EnergyNotValidException("Zakres adresów musi mieć postać np. 192.168.1.0/24");
        }
        long address = toLong(value.substring(0, slash));
        int prefix = Integer.parseInt(value.substring(slash + 1));
        if (prefix < MIN_PREFIX || prefix > 32) {
            throw new EnergyNotValidException("Zakres może mieć od /" + MIN_PREFIX + " (1022 adresy) do /32");
        }
        long size = 1L << (32 - prefix);
        long network = address & ~(size - 1) & 0xFFFFFFFFL;
        long last = network + size - 1;
        if (!isPrivate(network) || !isPrivate(last)) {
            throw new EnergyNotValidException("Skanować można tylko sieć domową (10.x.x.x, 172.16-31.x.x, 192.168.x.x)");
        }
        long from = prefix <= 30 ? network + 1 : network;
        long to = prefix <= 30 ? last - 1 : last;
        List<String> hosts = new ArrayList<>((int) (to - from + 1));
        for (long a = from; a <= to; a++) {
            hosts.add(toString(a));
        }
        return hosts;
    }

    /** Pojedynczy adres w sieci prywatnej, przycięty; inaczej {@link EnergyNotValidException}. */
    static String requirePrivateAddress(String ip) {
        String value = ip == null ? "" : ip.trim();
        if (!IPV4.matcher(value).matches()) {
            throw new EnergyNotValidException("Podaj adres IP urządzenia, np. 192.168.1.54");
        }
        if (!isPrivate(toLong(value))) {
            throw new EnergyNotValidException("Adres " + value + " nie jest adresem w sieci domowej");
        }
        return value;
    }

    /** Do sortowania adresów numerycznie ("192.168.1.9" przed "192.168.1.10"); zły adres = 0. */
    static long sortKey(String ip) {
        try {
            return ip != null && IPV4.matcher(ip).matches() ? toLong(ip) : 0;
        } catch (EnergyNotValidException e) {
            return 0;
        }
    }

    private static boolean isPrivate(long a) {
        return (a >>> 24) == 10 || (a >>> 20) == 0xAC1 || (a >>> 16) == 0xC0A8;
    }

    private static long toLong(String ip) {
        long result = 0;
        for (String part : ip.split("\\.")) {
            int octet = Integer.parseInt(part);
            if (octet > 255) {
                throw new EnergyNotValidException("Niepoprawny adres IP: " + ip);
            }
            result = (result << 8) | octet;
        }
        return result;
    }

    private static String toString(long a) {
        return ((a >>> 24) & 0xFF) + "." + ((a >>> 16) & 0xFF) + "." + ((a >>> 8) & 0xFF) + "." + (a & 0xFF);
    }
}
