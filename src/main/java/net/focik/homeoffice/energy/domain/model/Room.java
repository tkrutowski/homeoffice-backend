package net.focik.homeoffice.energy.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Pokój grupujący kanały pomiarowe na pulpicie, w widoku na żywo i w raportach. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Room {
    private Integer id;
    private String name;
    /** Kolor na wykresach ({@code #rrggbb}); {@code null} = frontend dobiera następny wolny z palety. */
    private String color;
    private Integer sortOrder;
}
