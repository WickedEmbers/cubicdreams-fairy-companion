package cubicdreams.fairycompanion.devclient;

final class FairyCompanionLog {
    private FairyCompanionLog() {}
    static void info(String s) { org.slf4j.LoggerFactory.getLogger("cubicdreams_fairy_companion_dev").info(s); }
}
