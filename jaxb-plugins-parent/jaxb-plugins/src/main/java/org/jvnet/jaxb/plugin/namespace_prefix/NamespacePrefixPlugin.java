package org.jvnet.jaxb.plugin.namespace_prefix;

import jakarta.xml.bind.annotation.XmlNs;
import jakarta.xml.bind.annotation.XmlSchema;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.sun.codemodel.JAnnotationArrayMember;
import com.sun.codemodel.JAnnotationUse;
import com.sun.codemodel.JAnnotationValue;
import com.sun.codemodel.JClass;
import com.sun.codemodel.JPackage;
import com.sun.codemodel.JStringLiteral;
import com.sun.tools.xjc.Options;
import com.sun.tools.xjc.Plugin;
import com.sun.tools.xjc.generator.bean.PackageOutlineImpl;
import com.sun.tools.xjc.model.CCustomizations;
import com.sun.tools.xjc.model.CPluginCustomization;
import com.sun.tools.xjc.model.Model;
import com.sun.tools.xjc.outline.Outline;
import com.sun.tools.xjc.outline.PackageOutline;
import com.sun.tools.xjc.reader.xmlschema.bindinfo.BIDeclaration;
import com.sun.tools.xjc.reader.xmlschema.bindinfo.BIXPluginCustomization;
import com.sun.tools.xjc.reader.xmlschema.bindinfo.BindInfo;
import com.sun.xml.xsom.XSAnnotation;
import com.sun.xml.xsom.XSSchema;
import com.sun.xml.xsom.impl.SchemaImpl;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * This plugin adds {@link jakarta.xml.bind.annotation.XmlNs} annotations to <i>package-info.java</i> files. Those annotations tells JAXB to generate XML schema's instances with specific namespaces
 * prefixes, instead of the auto-generated (ns1, ns2, ...) prefixes. Definition of thoses prefixes is done in the bindings.xml file.
 *
 * Bindings.xml file example:
 * <pre>
 *  &lt;?xml version=&quot;1.0&quot;?&gt;
 *  &lt;jaxb:bindings version=&quot;3.0&quot;
 *      xmlns:jaxb=&quot;https://jakarta.ee/xml/ns/jaxb&quot;
 *      xmlns:xsi=&quot;http://www.w3.org/2001/XMLSchema-instance&quot;
 *      xmlns:namespace=&quot;urn:jaxb.jvnet.org:plugin:namespace-prefix&quot;&gt;
 *
 *      &lt;jaxb:bindings schemaLocation=&quot;unireg-common-1.xsd&quot;&gt;
 *          &lt;jaxb:schemaBindings&gt;
 *              &lt;jaxb:package name=&quot;ch.vd.unireg.xml.common.v1&quot; /&gt;
 *          &lt;/jaxb:schemaBindings&gt;
 *          &lt;jaxb:bindings&gt;
 *              <b>&lt;namespace:prefix name=&quot;common-1&quot; /&gt;</b>
 *          &lt;/jaxb:bindings&gt;
 *      &lt;/jaxb:bindings&gt;
 *
 *  &lt;/jaxb:bindings&gt;
 * </pre>
 *
 * @author Manuel Siggen (c) 2012 Etat-de-Vaud (www.vd.ch)
 */
@SuppressWarnings("UnusedDeclaration")
public class NamespacePrefixPlugin extends Plugin {

    private static Log logger = LogFactory.getLog(NamespacePrefixPlugin.class);

    private boolean lax;

    @Override
    public String getOptionName() {
        return "Xnamespace-prefix";
    }

    @Override
    public String getUsage() {
        return "-Xnamespace-prefix : activate namespace prefix customizations\n"
            + "  -Xnamespace-prefix:lax : warn and keep the first binding for conflicting prefixes";
    }

    @Override
    public int parseArgument(Options options, String[] args, int index) {
        if ("-Xnamespace-prefix:lax".equals(args[index])) {
            lax = true;
            return 1;
        }
        return 0;
    }

    @Override
    public List<String> getCustomizationURIs() {
        return Arrays.asList(Customizations.NAMESPACE_URI, LegacyCustomizations.NAMESPACE_URI);
    }

    @Override
    public boolean isCustomizationTagName(String nsUri, String localName) {
        return (Customizations.NAMESPACE_URI.equals(nsUri) && Customizations.PREFIX_NAME.equals(localName)) ||
            (LegacyCustomizations.NAMESPACE_URI.equals(nsUri) && LegacyCustomizations.PREFIX_NAME.equals(localName));
    }

    @Override
    public boolean run(final Outline outline, final Options options, final ErrorHandler errorHandler) throws SAXException {

        final JClass xmlNsClass = outline.getCodeModel().ref(XmlNs.class);
        final JClass xmlSchemaClass = outline.getCodeModel().ref(XmlSchema.class);

        for (PackageOutline packageOutline : outline.getAllPackageContexts()) {
            final JPackage p = packageOutline._package();

            // get the target namespaces of all schemas that bind to the current package
            final Set<String> packageNamespaces = getPackageNamespace(packageOutline);

            // is there any prefix binding defined for the current package ?
            final Model packageModel = getPackageModel((PackageOutlineImpl) packageOutline);
            final Map<String, String> bindings = getPrefixBindings(packageModel, packageNamespaces, p.name(), errorHandler);
            acknowledgePrefixAnnotations(packageModel);

            if (bindings.isEmpty()) {
                // no prefix binding, nothing to do
                continue;
            }

            // add XML namespace prefix annotations
            final JAnnotationUse xmlSchemaAnnotation = getOrAddXmlSchemaAnnotation(p, xmlSchemaClass);
            if (xmlSchemaAnnotation == null) {
                throw new RuntimeException("Unable to get/add 'XmlSchema' annotation to package [" + p.name() + "]");
            }

            final JAnnotationArrayMember members = xmlSchemaAnnotation.paramArray("xmlns");
            bindings.forEach((prefix, uri) -> addNamespacePrefix(xmlNsClass, members, uri, prefix));
        }

        return true;
    }

    private static Set<String> getPackageNamespace(PackageOutline packageOutline) {
        final Map<String, Integer> map = getUriCountMap(packageOutline);
        return map == null ? Collections.<String>emptySet() : map.keySet();
    }

    /**
     * Make sure the prefix annotations have been acknowledged.
     *
     * @param packageModel the package model
     */
    private void acknowledgePrefixAnnotations(Model packageModel) {
        final CCustomizations customizations = packageModel.getCustomizations();
        if (customizations != null) {
            for (CPluginCustomization customization : customizations) {
                if (customization.element.getNamespaceURI().equals(Customizations.NAMESPACE_URI)) {
                    if (!customization.element.getLocalName().equals(Customizations.PREFIX_NAME)) {
                        throw new RuntimeException("Unrecognized element [" + customization.element.getLocalName() + "]");
                    }
                    customization.markAsAcknowledged();
                } else if (customization.element.getNamespaceURI().equals(LegacyCustomizations.NAMESPACE_URI)) {
                    if (!customization.element.getLocalName().equals(LegacyCustomizations.PREFIX_NAME)) {
                        throw new RuntimeException("Unrecognized element [" + customization.element.getLocalName() + "]");
                    }
                    logger.warn("Please migrate your namespace in xsd / xjb from " + LegacyCustomizations.NAMESPACE_URI + " to " + Customizations.NAMESPACE_URI);
                    customization.markAsAcknowledged();
                }
            }
        }
    }

    /**
     * Collects namespace prefix bindings from all schemas mapped to the same Java package.
     * Identical bindings are added only once. If a prefix is bound to different namespace URIs,
     * generation fails by default. In lax mode, the first binding is kept and a warning is reported.
     *
     * @param packageModel the XJC model containing the schemas
     * @param packageNamespace the target namespaces mapped to the package
     * @param packageName the Java package name used in diagnostics
     * @param errorHandler the handler for reporting conflicts
     * @return namespace URIs keyed by prefix in the order the bindings were accepted
     * @throws SAXException if a conflict occurs in strict mode or the error handler throws
     */
    private Map<String, String> getPrefixBindings(Model packageModel, Set<String> packageNamespace,
            String packageName, ErrorHandler errorHandler) throws SAXException {
        final Map<String, String> bindings = new LinkedHashMap<>();

        // loop on existing schemas (XSD files)
        for (XSSchema schema : packageModel.schemaComponent.getSchemas()) {

            final SchemaImpl s = (SchemaImpl) schema;
            final XSAnnotation annotation = s.getAnnotation();
            if (annotation == null) {
                continue;
            }

            final Object anno = annotation.getAnnotation();
            if (anno == null || !(anno instanceof BindInfo)) {
                continue;
            }

            final BindInfo b = (BindInfo) anno;
            final String targetNS = b.getOwner().getOwnerSchema().getTargetNamespace();

            if (!packageNamespace.contains(targetNS)) { // only consider schemas that bind the current package
                continue;
            }

            boolean targetPrefixSet = false;
            for (BIDeclaration declaration : b.getDecls()) {
                if (!(declaration instanceof BIXPluginCustomization)) {
                    continue;
                }
                final BIXPluginCustomization customization = (BIXPluginCustomization) declaration;
                final String uri = customization.element.getNamespaceURI();
                final String localName = customization.element.getLocalName();
                if (!Customizations.NAMESPACE_URI.equals(uri) && !LegacyCustomizations.NAMESPACE_URI.equals(uri)) {
                    continue;
                }
                if (!isCustomizationTagName(uri, localName)) {
                    throw new RuntimeException("Unrecognized element [" + localName + "]");
                }
                if (LegacyCustomizations.NAMESPACE_URI.equals(uri)) {
                    logger.warn("Please migrate your namespace in xsd / xjb from " + uri + " to " + Customizations.NAMESPACE_URI);
                }
                customization.markAsAcknowledged();
                if (!customization.element.hasAttribute("name")) {
                    continue;
                }

                final String prefix = customization.element.getAttribute("name");
                final String namespace = customization.element.hasAttribute("namespaceURI")
                    ? customization.element.getAttribute("namespaceURI") : targetNS;
                // Only the first accepted binding for the target namespace participates.
                final boolean isTargetNamespace = namespace.equals(targetNS);
                if (isTargetNamespace && targetPrefixSet) {
                    continue;
                }

                final String previous = bindings.get(prefix);
                if (previous != null && !previous.equals(namespace)) {
                    final SAXParseException conflict = new SAXParseException(
                        "Namespace prefix '" + prefix + "' is already bound to '" + previous
                            + "' in package '" + packageName + "' and cannot be bound to '" + namespace + "'.",
                        customization.getLocation());
                    if (lax) {
                        errorHandler.warning(conflict);
                        continue;
                    }
                    errorHandler.error(conflict);
                    throw conflict;
                }

                if (isTargetNamespace) {
                    targetPrefixSet = true;
                }
                bindings.put(prefix, namespace);
            }
        }
        return bindings;
    }

    private static void addNamespacePrefix(JClass xmlNsClass, JAnnotationArrayMember members, String namespace, String prefix) {
        final JAnnotationUse ns = members.annotate(xmlNsClass);
        ns.param("namespaceURI", namespace);
        ns.param("prefix", prefix);
    }

    private static JAnnotationUse getOrAddXmlSchemaAnnotation(JPackage p, JClass xmlSchemaClass) {

        JAnnotationUse xmlAnn = null;

        final Collection<JAnnotationUse> annotations = getAnnotations(p);
        if (annotations != null) {
            for (JAnnotationUse annotation : annotations) {
                final JClass clazz = getAnnotationJClass(annotation);
                if (clazz == xmlSchemaClass) {
                    xmlAnn = annotation;
                    break;
                }
            }
        }

        if (xmlAnn == null) {
            // XmlSchema annotation not found, let's add one
            xmlAnn = p.annotate(xmlSchemaClass);
        }

        return xmlAnn;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Integer> getUriCountMap(PackageOutline packageOutline) {
        try {
            final Field field = PackageOutlineImpl.class.getDeclaredField("uriCountMap");
            field.setAccessible(true);
            return (Map<String, Integer>) field.get(packageOutline);
        }
        catch (NoSuchFieldException e) {
            throw new RuntimeException("Unable to access 'uriCountMap' field for package outline [" + packageOutline._package().name() + "] : " + e.getMessage(), e);
        }
        catch (IllegalAccessException e) {
            throw new RuntimeException("Unable to find 'uriCountMap' field for package outline [" + packageOutline._package().name() + "] : " + e.getMessage(), e);
        }
    }

    private static Model getPackageModel(PackageOutlineImpl packageOutline) {
        try {
            final Field field = PackageOutlineImpl.class.getDeclaredField("_model");
            field.setAccessible(true);
            return (Model) field.get(packageOutline);
        }
        catch (NoSuchFieldException e) {
            throw new RuntimeException("Unable to access '_model' field for package outline [" + packageOutline._package().name() + "] : " + e.getMessage(), e);
        }
        catch (IllegalAccessException e) {
            throw new RuntimeException("Unable to find '_model' field for package outline [" + packageOutline._package().name() + "] : " + e.getMessage(), e);
        }
    }

    private static Collection<JAnnotationUse> getAnnotations(JPackage p) {
        return p.annotations();
    }

    private static JClass getAnnotationJClass(JAnnotationUse annotation) {
        return annotation.getAnnotationClass();
    }

    private static Map<String, JAnnotationValue> getAnnotationMemberValues(JAnnotationUse annotation) {
        return annotation.getAnnotationMembers();
    }


    private static String getStringAnnotationValue(JAnnotationValue val) {
        try {
            final Field clazzField = val.getClass().getDeclaredField("value");
            clazzField.setAccessible(true);
            final JStringLiteral j = (JStringLiteral) clazzField.get(val);
            return j == null ? null : j.str;
        }
        catch (IllegalAccessException e) {
            throw new RuntimeException("Unable to access 'value' field for class [" + val.getClass() + "] : " + e.getMessage(), e);
        }
        catch (NoSuchFieldException e) {
            throw new RuntimeException("Unable to find 'value' field for class [" + val.getClass() + "] : " + e.getMessage(), e);
        }
    }
}
