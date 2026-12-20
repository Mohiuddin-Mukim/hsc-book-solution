package bd.hscsolution.catalog.repository;
import bd.hscsolution.catalog.entity.Book;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
// সঠিক:
import org.springframework.data.domain.Pageable;


import java.util.*;
@Repository
public interface BookRepository extends JpaRepository<Book,UUID> {
    Page<Book> findBySubjectIdOrderByTitleAsc(UUID subjectId, Pageable pageable);
    boolean existsByCoverMediaAssetId(UUID mediaAssetId);
    Page<Book> findBySubjectIdAndActiveTrueOrderByTitleAsc(UUID subjectId, Pageable pageable);
    @Query("select b from Book b where b.subject.id=:subjectId and b.active=true and (b.paperId=:paperId or b.paperId is null) order by b.title asc")
    Page<Book> findVisibleForSubjectPaper(@Param("subjectId") UUID subjectId, @Param("paperId") UUID paperId, Pageable pageable);
}
