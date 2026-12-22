import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * Herramienta minima ejecutada con Root via app_process para consultar/editar el alcance
 * (scope) del modulo com.k70ace.tuner en la base de datos de LSPosed.
 * Uso: LspScopeTool <db> list|add|remove [pkg]
 *
 * Nota: LSPosed mantiene el alcance en cache en memoria; los cambios en la DB se aplican
 * de forma segura tras reiniciar el sistema.
 */
public class LspScopeTool {
    private static final String MODULE = "com.k70ace.tuner";

    public static void main(String[] args) {
        if (args.length < 2) {
            System.out.println("error=uso: LspScopeTool <db> list|add|remove [pkg]");
            System.exit(1);
        }
        String dbPath = args[0];
        String op = args[1];
        String pkg = args.length > 2 ? args[2] : "";
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READWRITE);
            if ("list".equals(op)) {
                printList(db);
            } else if ("add".equals(op)) {
                if (pkg.isEmpty()) throw new IllegalArgumentException("falta paquete");
                ContentValues cv = new ContentValues();
                cv.put("module_pkg_name", MODULE);
                cv.put("app_pkg_name", pkg);
                cv.put("user_id", 0);
                long id = db.insertWithOnConflict("scope", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                System.out.println("changed=" + (id >= 0 ? 1 : 0));
                if (id < 0) {
                    // Ya existia (CONFLICT_IGNORE devuelve -1 en algunas versiones); comprobar.
                    Cursor c = db.rawQuery("select count(*) from scope where module_pkg_name=? and app_pkg_name=? and user_id=0",
                            new String[] { MODULE, pkg });
                    try {
                        if (c.moveToNext() && c.getInt(0) > 0) {
                            System.out.println("changed=0");
                            System.out.println("present=1");
                        }
                    } finally {
                        c.close();
                    }
                }
                printList(db);
            } else if ("remove".equals(op)) {
                if (pkg.isEmpty()) throw new IllegalArgumentException("falta paquete");
                int n = db.delete("scope", "module_pkg_name=? and app_pkg_name=? and user_id=0",
                        new String[] { MODULE, pkg });
                System.out.println("removed=" + n);
                printList(db);
            } else {
                throw new IllegalArgumentException("operacion desconocida");
            }
            System.out.println("ok=1");
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("error=" + (msg == null ? t.getClass().getSimpleName() : msg.replace('\n', ' ')));
            System.exit(2);
        } finally {
            if (db != null) {
                try {
                    db.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void printList(SQLiteDatabase db) {
        Cursor c = db.rawQuery(
                "select app_pkg_name from scope where module_pkg_name=? and user_id=0 order by app_pkg_name",
                new String[] { MODULE });
        try {
            while (c.moveToNext()) {
                System.out.println("scope " + c.getString(0));
            }
        } finally {
            c.close();
        }
    }
}
