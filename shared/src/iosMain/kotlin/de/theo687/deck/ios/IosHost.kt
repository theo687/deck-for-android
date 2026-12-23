package de.theo687.deck.ios

import de.theo687.deck.data.auth.CredentialStorage

/** Was die gemeinsame App von der Swift-Hülle braucht. Alle Apple-Frameworks bleiben auf der Swift-Seite. */
interface IosHost {
    /** Schlüsselbund-Eintrag eines Kontos; Platz 0 ist der bisherige. */
    fun credentials(slot: Int): CredentialStorage

    /** Webseiten in der App öffnen (Anmeldung), alles andere an das System geben. */
    fun openUrl(url: String)

    /** Den In-App-Browser schließen, falls er offen ist. */
    fun closeBrowser()

    /** Leeres Verzeichnis für heruntergeladene Anhänge. */
    fun attachmentDirectory(): String

    /** Heruntergeladene Datei anzeigen (Quick Look, inklusive Teilen). */
    fun previewFile(path: String)

    /** Dunkle Statusleisten-Schrift auf hellem Hintergrund. */
    fun setDarkStatusBarIcons(dark: Boolean)

    /** Meldet, ob Benachrichtigungen erlaubt sind. */
    fun notificationPermission(result: (Boolean) -> Unit)

    /** Fragt die Berechtigung an; hat iOS schon entschieden, kommt die Antwort ohne Dialog. */
    fun requestNotificationPermission(result: (Boolean) -> Unit)

    fun openNotificationSettings()

    fun showNotification(title: String, body: String)

    /** Plant den Hintergrundabgleich frühestens nach [intervalMinutes] oder bricht ihn ab. */
    fun scheduleRefresh(enabled: Boolean, intervalMinutes: Int)

    /** Stand für das Homescreen-Widget (JSON, siehe WidgetSnapshot). */
    fun updateWidget(json: String)
}
