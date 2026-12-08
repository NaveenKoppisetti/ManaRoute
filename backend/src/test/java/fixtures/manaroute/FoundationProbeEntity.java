package fixtures.manaroute;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "foundation_probe")
public class FoundationProbeEntity {

    @Id
    private Long id;
}
