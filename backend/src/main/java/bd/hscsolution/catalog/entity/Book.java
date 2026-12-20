package bd.hscsolution.catalog.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Getter
@Table(name = "book")
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    public UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id")
    public Subject subject;
    @Column(nullable = false, length = 240)
    public String title;
    @Column(name = "title_en", length = 240)
    public String titleEn;
    @Column(name = "title_bn", length = 240)
    public String titleBn;
    @Column(length = 160)
    public String publisher;
    @Column(length = 30)
    public String isbn;

    @Column(name = "paper_id")
    public UUID paperId;
    @Column(name = "cover_media_asset_id")
    public UUID coverMediaAssetId;
    @Column(name = "is_active", nullable = false)
    public boolean active = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    public String metadata = "{}";
}
