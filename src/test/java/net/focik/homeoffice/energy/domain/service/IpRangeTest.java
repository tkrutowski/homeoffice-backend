package net.focik.homeoffice.energy.domain.service;

import net.focik.homeoffice.energy.domain.exception.EnergyNotValidException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("IpRange - zakres adresów do skanu sieci domowej")
class IpRangeTest {

    @Test
    @DisplayName("/24 daje 254 hosty bez adresu sieci i rozgłoszeniowego")
    void hostsOf24() {
        List<String> hosts = IpRange.hosts("192.168.1.0/24");
        assertThat(hosts).hasSize(254).startsWith("192.168.1.1").endsWith("192.168.1.254");
    }

    @Test
    @DisplayName("adres w środku sieci jest sprowadzany do adresu sieci")
    void normalizesNetwork() {
        assertThat(IpRange.hosts(" 10.0.5.77/30 ")).containsExactly("10.0.5.77", "10.0.5.78");
        assertThat(IpRange.hosts("172.16.0.9/32")).containsExactly("172.16.0.9");
    }

    @Test
    @DisplayName("/22 to największy zakres (1022 adresy)")
    void largestRange() {
        assertThat(IpRange.hosts("192.168.0.0/22")).hasSize(1022);
        assertThatThrownBy(() -> IpRange.hosts("192.168.0.0/21")).isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("tylko sieci prywatne - backend nie skanuje internetu")
    void onlyPrivateNetworks() {
        assertThatThrownBy(() -> IpRange.hosts("8.8.8.0/24")).isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> IpRange.hosts("172.32.0.0/24")).isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> IpRange.requirePrivateAddress("1.1.1.1")).isInstanceOf(EnergyNotValidException.class);
        assertThat(IpRange.requirePrivateAddress(" 172.31.255.1 ")).isEqualTo("172.31.255.1");
    }

    @Test
    @DisplayName("zły format to czytelny błąd, nie wyjątek parsowania")
    void badFormat() {
        assertThatThrownBy(() -> IpRange.hosts("192.168.1.0")).isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> IpRange.hosts("192.168.1.300/24")).isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> IpRange.hosts(null)).isInstanceOf(EnergyNotValidException.class);
        assertThatThrownBy(() -> IpRange.requirePrivateAddress("http://192.168.1.5")).isInstanceOf(EnergyNotValidException.class);
    }

    @Test
    @DisplayName("sortowanie numeryczne adresów")
    void sortKey() {
        assertThat(IpRange.sortKey("192.168.1.9")).isLessThan(IpRange.sortKey("192.168.1.10"));
    }
}
