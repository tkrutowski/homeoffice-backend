package net.focik.homeoffice.energy.infrastructure.dto;

import jakarta.persistence.*;
import lombok.*;
import net.focik.homeoffice.audit.AuditableEntity;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "energy_bill")
public class BillDbDto extends AuditableEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    private String number;
    @Column(name = "period_from")
    private LocalDate periodFrom;
    @Column(name = "period_to")
    private LocalDate periodTo;
    @Column(name = "tariff_name")
    private String tariffName;
    private String ppe;
    @Column(name = "consumption_kwh")
    private BigDecimal consumptionKwh;
    @Column(name = "net_total")
    private BigDecimal netTotal;
    @Column(name = "vat_total")
    private BigDecimal vatTotal;
    @Column(name = "gross_total")
    private BigDecimal grossTotal;
    @Column(name = "excise_amount")
    private BigDecimal exciseAmount;
    @Column(name = "annual_kwh")
    private BigDecimal annualKwh;
    @Column(name = "prior_period_kwh")
    private BigDecimal priorPeriodKwh;
    @Column(name = "file_url")
    private String fileUrl;
    private String note;
    @Builder.Default
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT) // dwie listy EAGER pobierane JOIN-em = MultipleBagFetchException przy starcie
    @JoinColumn(name = "id_bill", nullable = false)
    @OrderBy("readingDate")
    private List<BillReadingDbDto> readings = new ArrayList<>();
    @Builder.Default
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT) // dwie listy EAGER pobierane JOIN-em = MultipleBagFetchException przy starcie
    @JoinColumn(name = "id_bill", nullable = false)
    @OrderBy("sortOrder")
    private List<BillLineDbDto> lines = new ArrayList<>();
}
