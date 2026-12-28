package org.jvnet.jaxb.tests.elementwrapper;

import java.io.StringReader;
import java.util.Arrays;

import javax.xml.namespace.QName;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.stream.StreamSource;

import air.SearchModifiers;
import common.Provider;
import generated.Order;
import hotel.Hotel;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import shared.Other;

public class ElementWrapperNamespaceTest {

    private static final String AIR = "urn:air";
    private static final String COMMON = "urn:common";
    private static final String DEFAULT = "##default";

    @Test
    public void unmarshalsItemsInTheirSchemaNamespace() throws Exception {
        final String xml = "<a:SearchModifiers xmlns:a='urn:air' xmlns:c='urn:common'>"
            + "<a:PreferredProviders><c:Provider Code='1G'/></a:PreferredProviders>"
            + "<c:Remarks><c:Remark>remark</c:Remark></c:Remarks>"
            + "<a:Cabins><a:Cabin>Y</a:Cabin></a:Cabins>"
            + "<a:Notes><Note>note</Note></a:Notes>"
            + "</a:SearchModifiers>";

        final SearchModifiers modifiers = (SearchModifiers) JAXBContext.newInstance(SearchModifiers.class)
            .createUnmarshaller().unmarshal(new StreamSource(new StringReader(xml)));

        Assertions.assertEquals(1, modifiers.getPreferredProviders().size());
        Assertions.assertEquals("1G", modifiers.getPreferredProviders().get(0).getCode());
        Assertions.assertEquals(Arrays.asList("remark"), modifiers.getRemarks());
        Assertions.assertEquals(Arrays.asList("Y"), modifiers.getCabins());
        Assertions.assertEquals(Arrays.asList("note"), modifiers.getNotes());
    }

    @Test
    public void marshalsWrappersAndItemsInTheirSchemaNamespace() throws Exception {
        final Provider provider = new Provider();
        provider.setCode("1G");
        final SearchModifiers modifiers = new SearchModifiers();
        modifiers.getPreferredProviders().add(provider);
        modifiers.getRemarks().add("remark");
        modifiers.getCabins().add("Y");
        modifiers.getNotes().add("note");

        final Document document = marshal(SearchModifiers.class, modifiers);

        assertWrapperAndItem(document, AIR, "PreferredProviders", COMMON, "Provider");
        assertWrapperAndItem(document, COMMON, "Remarks", COMMON, "Remark");
        assertWrapperAndItem(document, AIR, "Cabins", AIR, "Cabin");
        assertWrapperAndItem(document, AIR, "Notes", null, "Note");
    }

    @Test
    public void marshalsQualifiedItemsOfUnqualifiedSchema() throws Exception {
        final Hotel hotel = new Hotel();
        hotel.getRates().add("BAR");

        assertWrapperAndItem(marshal(Hotel.class, hotel), null, "Rates", "urn:hotel", "Rate");
    }

    @Test
    public void marshalsItemsOfTypeOutsideTheMainNamespaceOfItsPackage() throws Exception {
        final Other other = new Other();
        other.getTags().add("tag");

        final Document document = marshal(Other.class, new JAXBElement<>(new QName("root"), Other.class, other));

        assertWrapperAndItem(document, "urn:shared:other", "Tags", "urn:shared:main", "Tag");
    }

    @Test
    public void annotatesOnlyWhatDiffersFromTheDefaults() throws Exception {
        assertAnnotations(SearchModifiers.class, "preferredProviders", DEFAULT, false, false, COMMON, true, false);
        assertAnnotations(SearchModifiers.class, "remarks", COMMON, false, false, COMMON, false, false);
        assertAnnotations(SearchModifiers.class, "cabins", DEFAULT, true, true, DEFAULT, true, true);
        assertAnnotations(SearchModifiers.class, "notes", DEFAULT, false, false, "", false, false);
        assertAnnotations(Order.class, "items", DEFAULT, true, false, DEFAULT, true, false);
    }

    private static Document marshal(Class<?> type, Object object) throws JAXBException {
        final DOMResult result = new DOMResult();
        JAXBContext.newInstance(type).createMarshaller().marshal(object, result);
        return (Document) result.getNode();
    }

    private static void assertWrapperAndItem(Document document, String wrapperNamespace, String wrapperName,
                                             String itemNamespace, String itemName) {
        final Node wrapper = document.getElementsByTagNameNS("*", wrapperName).item(0);
        Assertions.assertEquals(wrapperNamespace, wrapper.getNamespaceURI(), wrapperName);
        final Node item = wrapper.getFirstChild();
        Assertions.assertEquals(itemName, item.getLocalName());
        Assertions.assertEquals(itemNamespace, item.getNamespaceURI(), itemName);
    }

    private static void assertAnnotations(Class<?> type, String field,
                                          String wrapperNamespace, boolean wrapperRequired, boolean wrapperNillable,
                                          String itemNamespace, boolean itemRequired, boolean itemNillable)
        throws NoSuchFieldException {
        final XmlElementWrapper wrapper = type.getDeclaredField(field).getAnnotation(XmlElementWrapper.class);
        Assertions.assertEquals(wrapperNamespace, wrapper.namespace(), field);
        Assertions.assertEquals(wrapperRequired, wrapper.required(), field);
        Assertions.assertEquals(wrapperNillable, wrapper.nillable(), field);
        final XmlElement item = type.getDeclaredField(field).getAnnotation(XmlElement.class);
        Assertions.assertEquals(itemNamespace, item.namespace(), field);
        Assertions.assertEquals(itemRequired, item.required(), field);
        Assertions.assertEquals(itemNillable, item.nillable(), field);
    }
}
