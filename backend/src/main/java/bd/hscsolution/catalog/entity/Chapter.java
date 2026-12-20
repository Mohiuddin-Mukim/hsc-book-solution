package bd.hscsolution.catalog.entity;

import jakarta.persistence.*;
import lombok.Getter;

import java.util.UUID;

@Entity
@Getter
@Table(name = "chapter", uniqueConstraints = @UniqueConstraint(columnNames = {"paper_id", "code"}))
public class Chapter {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    public UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paper_id")
    public Paper paper;
    @Column(nullable = false, length = 40)
    public String code;
    @Column(nullable = false, length = 200)
    public String title;
    @Column(name = "title_en", length = 200)
    public String titleEn;
    @Column(name = "title_bn", length = 200)
    public String titleBn;
    @Column(name = "display_order", nullable = false)
    public int displayOrder;
    @Column(name = "is_active", nullable = false)
    public boolean active = true;
    @Column(name = "cover_media_asset_id")
    public java.util.UUID coverMediaAssetId;
}
