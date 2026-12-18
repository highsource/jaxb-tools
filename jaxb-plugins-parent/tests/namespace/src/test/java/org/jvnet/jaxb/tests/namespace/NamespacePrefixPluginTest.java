package org.jvnet.jaxb.tests.namespace;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.annotation.XmlNs;
import jakarta.xml.bind.annotation.XmlSchema;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;

class NamespacePrefixPluginTest {

    private static final String BASE_PACKAGE =
        "org.jvnet.jaxb.test.namespace.";

    @Test
    void testNamespaceA() throws ClassNotFoundException {
        Assertions.assertEquals(
            Map.of("a", "a"),
            getNamespaceMappings("a"));
    }

    @Test
    void testNamespaceB() throws ClassNotFoundException {
        Assertions.assertEquals(
            Map.of(
                "b", "b",
                "a", "aprefix"),
            getNamespaceMappings("b"));
    }

    @Test
    void testNamespaceC() throws ClassNotFoundException {
        Assertions.assertEquals(
            Map.of(
                "c", "creal",
                "a", "aprefix",
                "b", "bprefix"),
            getNamespaceMappings("c"));
    }

    private static Map<String, String> getNamespaceMappings(
        String packageName) throws ClassNotFoundException {

        final Class<?> packageInfo = Class.forName(
            BASE_PACKAGE + packageName + ".package-info");

        final XmlSchema schema =
            packageInfo.getPackage().getAnnotation(XmlSchema.class);

        Assertions.assertNotNull(schema);

        return Arrays.stream(schema.xmlns())
            .collect(Collectors.toMap(
                XmlNs::namespaceURI,
                XmlNs::prefix));
    }

    @Test
    void testForeignNamespaceWithoutTargetNamespaceMapping()
        throws ClassNotFoundException {

        Assertions.assertEquals(
            Map.of("a", "aprefix"),
            getNamespaceMappings("d"));
    }

    @Test
    void testExplicitEmptyPrefixTakesPrecedence()
        throws ClassNotFoundException {

        Assertions.assertEquals(
            Map.of("e", ""),
            getNamespaceMappings("e"));
    }

    @Test
    void testExplicitEmptyNamespaceURI()
        throws ClassNotFoundException {

        Assertions.assertEquals(
            Map.of(
                "", "",
                "f", "fprefix"),
            getNamespaceMappings("f"));
    }

    @Test
    void testNoPrefixCustomization()
        throws ClassNotFoundException {

        Assertions.assertTrue(
            getNamespaceMappings("g").isEmpty());
    }

    @Test
    void testValidMappingsAcrossSchemasInSamePackage()
        throws ClassNotFoundException {

        Assertions.assertEquals(
            Map.of(
                "l", "lprefix",
                "m", "mprefix"),
            getNamespaceMappings("combined"));
    }

    @Test
    void testLegacyNamespaceCustomizations()
        throws ClassNotFoundException {

        Assertions.assertEquals(
            Map.of(
                "n", "nprefix",
                "a", "aprefix",
                "b", "bprefix"),
            getNamespaceMappings("n"));
    }

    @Test
    void testMarshalWithExplicitEmptyPrefix() throws Exception {
        final var factory =
            new org.jvnet.jaxb.test.namespace.e.ObjectFactory();

        final var value = factory.createEType();
        value.setValue("test");

        final JAXBContext context = JAXBContext.newInstance(
            org.jvnet.jaxb.test.namespace.e.ObjectFactory.class);

        final Marshaller marshaller = context.createMarshaller();
        marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);

        final StringWriter writer = new StringWriter();
        marshaller.marshal(factory.createE(value), writer);

        final var documentBuilderFactory =
            DocumentBuilderFactory.newInstance();

        documentBuilderFactory.setNamespaceAware(true);

        final var document = documentBuilderFactory
            .newDocumentBuilder()
            .parse(new InputSource(new StringReader(writer.toString())));

        final var root = document.getDocumentElement();

        Assertions.assertEquals("e", root.getNamespaceURI());
        Assertions.assertEquals("e", root.getLocalName());
        Assertions.assertNull(root.getPrefix());
    }
}
