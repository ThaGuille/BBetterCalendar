package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

// ExemptPackages resuelve paquetes con PackageManager; en Android 11+ solo ve los que el manifiesto
// declara en <queries>. Cada intent que resuelve ExemptPackages tiene que estar declarado.
public class ManifestQueriesTest {

    private static Set<String> queryActions() throws Exception {
        // El directorio de trabajo de los tests de Gradle es el del modulo (app/).
        File manifest = new File("src/main/AndroidManifest.xml");
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest);
        Set<String> actions = new HashSet<>();
        NodeList queries = doc.getElementsByTagName("queries");
        for (int i = 0; i < queries.getLength(); i++) {
            NodeList actionNodes = ((Element) queries.item(i)).getElementsByTagName("action");
            for (int j = 0; j < actionNodes.getLength(); j++) {
                actions.add(((Element) actionNodes.item(j)).getAttribute("android:name"));
            }
        }
        return actions;
    }

    @Test
    public void inCallServiceIsQueryable_soTheCallScreenIsExemptOnAndroid11() throws Exception {
        assertTrue(queryActions().contains("android.telecom.InCallService"));
    }

    @Test
    public void everyIntentExemptPackagesResolvesIsQueryable() throws Exception {
        Set<String> actions = queryActions();
        assertTrue(actions.contains("android.intent.action.MAIN")); // HOME
        assertTrue(actions.contains("android.intent.action.ASSIST"));
        assertTrue(actions.contains("android.intent.action.DIAL"));
        assertTrue(actions.contains("android.content.pm.action.REQUEST_PERMISSIONS"));
    }
}
