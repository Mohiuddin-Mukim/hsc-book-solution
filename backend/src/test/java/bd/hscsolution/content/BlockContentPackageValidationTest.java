package bd.hscsolution.content;

import bd.hscsolution.media.MediaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BlockContentPackageValidationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private JdbcTemplate db;
    private BlockContentService service;
    private final UUID chapterId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @BeforeEach void setUp() {
        db=mock(JdbcTemplate.class);
        when(db.queryForObject(eq("select exists(select 1 from chapter where id=? and is_active=true)"),eq(Boolean.class),any(UUID.class))).thenReturn(true);
        service=new BlockContentService(db,mapper,mock(MediaService.class));
    }

    @Test void acceptsChemistryPhysicsAndMathematicsSamples() throws Exception {
        for(String name:new String[]{"chemistry-chapter-package.json","physics-chapter-package.json","mathematics-chapter-package.json"}) {
            JsonNode root=mapper.readTree(getClass().getResourceAsStream("/phase20/"+name));
            assertTrue((Boolean)service.validatePackage(root,chapterId).get("valid"),name+" should validate");
        }
    }

    @Test void acceptsPhase24BilingualSubjectAndChunkSamples() throws Exception {
        for(String name:new String[]{"higher-math-example.json","higher-math-exercises.json","physics-cq.json","chemistry-mcq.json","chunk-part-01.json","chunk-part-02.json"}) {
            com.fasterxml.jackson.databind.node.ObjectNode root=(com.fasterxml.jackson.databind.node.ObjectNode)
                    mapper.readTree(getClass().getResourceAsStream("/phase24/"+name));
            root.put("chapterId",chapterId.toString());
            var result=service.validatePackage(root,chapterId);
            assertTrue((Boolean)result.get("valid"),name+" should validate: "+result.get("errors"));
        }
    }

    @Test void acceptsSameQuestionWithTwoLanguageVersions() throws Exception {
        JsonNode root=mapper.readTree(getClass().getResourceAsStream("/phase21/chemistry-bilingual-chapter-package.json"));
        assertTrue((Boolean)service.validatePackage(root,chapterId).get("valid"),
                "one Question externalId may contain a primary language and one distinct translation");
    }

    @Test void acceptsUppercaseLanguageCodesCatalogTitlesSourceMetadataAndExpandedBlockTypes() throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode root=(com.fasterxml.jackson.databind.node.ObjectNode)
                mapper.readTree(getClass().getResourceAsStream("/phase21/chemistry-bilingual-chapter-package.json"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.withArray("blocks").get(0)).put("blockType","EXAMPLE");
        root.putObject("chapter").put("titleBn","রসায়ন").put("titleEn","Chemistry");
        var question=(com.fasterxml.jackson.databind.node.ObjectNode)root.at("/blocks/0/items/0/question");
        question.put("languageCode","BN").put("sourceLabel","Board Exam").put("sourceYear",2024).put("sourceTag","Dhaka Board 2024");
        ((com.fasterxml.jackson.databind.node.ObjectNode)question.withArray("translations").get(0)).put("languageCode","EN");
        var result=service.validatePackage(root,chapterId);
        assertTrue((Boolean)result.get("valid"),result.get("errors").toString());
    }

    @Test void rejectsDuplicateLanguageInQuestionTranslations() throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode root=(com.fasterxml.jackson.databind.node.ObjectNode)
                mapper.readTree(getClass().getResourceAsStream("/phase21/chemistry-bilingual-chapter-package.json"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.at("/blocks/0/items/0/question/translations/0"))
                .put("languageCode","bn");
        var result=service.validatePackage(root,chapterId);
        assertFalse((Boolean)result.get("valid"));
        assertTrue(result.get("errors").toString().contains("DUPLICATE_LANGUAGE"));
    }

    @Test void rejectsUnknownRootProperty() throws Exception {
        JsonNode root=mapper.readTree("{\"schemaVersion\":\"2.0\",\"packageType\":\"HSC_CHAPTER_PACKAGE\",\"blocks\":[{\"blockType\":\"CUSTOM\",\"items\":[]}],\"unexpected\":true}");
        var result=service.validatePackage(root,chapterId);
        assertFalse((Boolean)result.get("valid"));
        assertTrue(result.get("errors").toString().contains("UNKNOWN_PROPERTY"));
    }

    @Test void rejectsInvalidMcqCorrectAnswerCount() throws Exception {
        JsonNode root=mapper.readTree("{\"schemaVersion\":\"2.0\",\"packageType\":\"HSC_CHAPTER_PACKAGE\",\"blocks\":[{\"blockType\":\"EXERCISE\",\"items\":[{\"nodeType\":\"QUESTION\",\"question\":{\"externalId\":\"q1\",\"questionType\":\"MCQ\",\"stem\":\"Stem\",\"mcqOptions\":[{\"optionKey\":\"A\",\"optionText\":\"A\",\"correct\":false},{\"optionKey\":\"B\",\"optionText\":\"B\",\"correct\":false}]}}]}]}");
        var result=service.validatePackage(root,chapterId);
        assertFalse((Boolean)result.get("valid"));
        assertTrue(result.get("errors").toString().contains("MCQ_CORRECT_COUNT"));
    }
}
