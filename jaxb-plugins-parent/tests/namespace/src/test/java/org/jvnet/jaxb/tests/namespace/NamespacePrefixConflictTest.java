package org.jvnet.jaxb.tests.namespace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.tools.xjc.Driver;
import com.sun.tools.xjc.XJCListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.SAXParseException;

import static org.junit.jupiter.api.Assertions.*;

class NamespacePrefixConflictTest {

    @TempDir
    Path output;

    @Test
    void rejectsDuplicatePrefix() throws Exception {
        generate("duplicate-prefix", false, "h");
    }

    @Test
    void rejectsConflictEvenWithLaterValidBinding() throws Exception {
        generate("valid-mapping-after-conflict", false, "i");
    }

    @Test
    void rejectsConflictAcrossSchemasInOnePackage() throws Exception {
        generate("cross-schema-conflict", false, "j", "k");
    }

    @Test
    void laxKeepsFirstBinding() throws Exception {
        generate("duplicate-prefix", true, "h");
        assertEquals(Map.of("shared", "a", "hprefix", "h"), mappings("h"));
    }

    @Test
    void laxAllowsLaterValidBindingForRejectedNamespace() throws Exception {
        generate("valid-mapping-after-conflict", true, "i");
        assertEquals(Map.of("shared", "a", "bprefix", "b", "iprefix", "i"), mappings("i"));
    }

    @Test
    void laxKeepsOneBindingAcrossSchemasInOnePackage() throws Exception {
        generate("cross-schema-conflict", true, "j", "k");
        Map<String, String> bindings = mappings("shared");
        assertEquals(1, bindings.size());
        // XJC may visit the schemas in either order.
        assertTrue("j".equals(bindings.get("shared")) || "k".equals(bindings.get("shared")));
    }

    @Test
    void ignoredTargetPrefixDoesNotConflictWithForeignBindingInEitherOrder() throws Exception {
        Path input = Path.of("src/test/resources/conflicts/cross-schema-conflict").toAbsolutePath();
        Diagnostics diagnostics = new Diagnostics();
        int result = Driver.run(new String[] {
            "-extension", "-Xnamespace-prefix", "-d", output.toString(),
            "-b", input.resolve("target-prefix-order.xjb").toString(),
            input.resolve("j.xsd").toString(), input.resolve("k.xsd").toString()
        }, diagnostics);

        assertEquals(0, result, diagnostics.errors.toString());
        assertTrue(diagnostics.errors.isEmpty(), diagnostics.errors.toString());
        assertFalse(diagnostics.warnings.stream().anyMatch(message -> message.contains("prefix 'shared'")),
            diagnostics.warnings.toString());
        assertEquals(Map.of("own", "j", "shared", "a"), mappings("j"));
        assertEquals(Map.of("own", "k", "shared", "a"), mappings("k"));
    }

    private void generate(String fixture, boolean lax, String... schemas) throws Exception {
        Path input = Path.of("src/test/resources/conflicts", fixture).toAbsolutePath();
        List<String> args = new ArrayList<>(List.of("-extension", "-Xnamespace-prefix",
            "-d", output.toString(), "-b", input.resolve("binding.xjb").toString()));
        if (lax) {
            args.add("-Xnamespace-prefix:lax");
        }
        for (String schema : schemas) {
            args.add(input.resolve(schema + ".xsd").toString());
        }

        Diagnostics diagnostics = new Diagnostics();
        int result = Driver.run(args.toArray(new String[0]), diagnostics);
        if (lax) {
            assertEquals(0, result, diagnostics.errors.toString());
            assertTrue(diagnostics.errors.isEmpty(), diagnostics.errors.toString());
        } else {
            assertNotEquals(0, result);
        }
        List<String> messages = lax ? diagnostics.warnings : diagnostics.errors;
        assertTrue(messages.stream().anyMatch(message -> message.contains("prefix 'shared'")),
            messages.toString());
    }

    private Map<String, String> mappings(String packageName) throws Exception {
        Path file = output.resolve("org/jvnet/jaxb/test/namespace")
            .resolve(packageName).resolve("package-info.java");
        Pattern mapping = Pattern.compile("XmlNs\\(namespaceURI\\s*=\\s*\"([^\"]*)\",\\s*prefix\\s*=\\s*\"([^\"]*)\"\\)");
        Matcher matcher = mapping.matcher(Files.readString(file));
        Map<String, String> bindings = new HashMap<>();
        while (matcher.find()) {
            assertNull(bindings.put(matcher.group(2), matcher.group(1)), "Duplicate prefix " + matcher.group(2));
        }
        return bindings;
    }

    private static class Diagnostics extends XJCListener {
        final List<String> errors = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();

        @Override
        public void error(SAXParseException exception) {
            errors.add(exception.getMessage());
        }

        @Override
        public void fatalError(SAXParseException exception) {
            error(exception);
        }

        @Override
        public void warning(SAXParseException exception) {
            warnings.add(exception.getMessage());
        }

        @Override
        public void info(SAXParseException exception) {
        }
    }
}
