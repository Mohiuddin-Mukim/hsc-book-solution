package bd.hscsolution.student.ui;

import static org.junit.Assert.*;
import org.junit.Test;

public class ReaderHtmlTest {
    @Test public void escapesRawHtml() {
        String out = ReaderHtml.escapeAndFormat("<script>alert(1)</script>");
        assertFalse(out.contains("<script>"));
        assertTrue(out.contains("&lt;script&gt;"));
    }
    @Test public void detectsMath() {
        assertTrue(ReaderHtml.containsMath("x^2 + \\(y\\)"));
        assertTrue(ReaderHtml.containsMath("$$x^2$$"));
        assertFalse(ReaderHtml.containsMath("Bangla text"));
    }

    @Test public void keepsDollarDelimitedLatexForMathJax() {
        String out = ReaderHtml.escapeAndFormat("$\\text{g}$");
        assertTrue(out.contains("$\\text{g}$"));
    }

    @Test public void wrapsRawScientificPowersAndSubscripts() {
        String out = ReaderHtml.escapeAndFormat("v^2 + H_2O");
        assertTrue(out.contains("\\(v^{2}\\)"));
        assertTrue(out.contains("\\(H_{2}\\)"));
    }

    @Test public void convertsGeometryParallelNotation() {
        String out = ReaderHtml.escapeAndFormat("AB // CD");
        assertTrue(out.contains("\\parallel"));
    }
}
