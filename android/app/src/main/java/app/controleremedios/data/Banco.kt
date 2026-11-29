package app.controleremedios.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Mesmo modelo do db/schema.sql da versão web. Horário é gravado como "HH:mm:ss", data como
 * "yyyy-MM-ddTHH:mm:ss" e dosagem como texto decimal ("50.00"), para não perder precisão.
 */
class Banco(context: Context) : SQLiteOpenHelper(context, "remedios.db", null, VERSAO) {

    companion object {
        // 2: HorarioMedicamento.Horario aceita NULL (sem horário definido)
        const val VERSAO = 2
    }

    // As chaves estrangeiras são ligadas só depois do onUpgrade: recriar a tabela de horários
    // (necessário para tirar o NOT NULL no SQLite) não é possível com elas ativas.
    override fun onOpen(db: SQLiteDatabase) {
        if (!db.isReadOnly) db.execSQL("PRAGMA foreign_keys = ON")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE Medicamento (
                Id                INTEGER PRIMARY KEY AUTOINCREMENT,
                Nome              TEXT NOT NULL,
                DosagemMiligramas TEXT NOT NULL
            )
            """
        )
        db.execSQL(
            """
            CREATE TABLE HorarioMedicamento (
                Id            INTEGER PRIMARY KEY AUTOINCREMENT,
                IdMedicamento INTEGER NOT NULL REFERENCES Medicamento (Id),
                Horario       TEXT NULL, -- NULL = sem horário definido
                Quantidade    INTEGER NULL
            )
            """
        )
        db.execSQL(
            """
            CREATE TABLE Ingestao (
                Id                   INTEGER PRIMARY KEY AUTOINCREMENT,
                IdHorarioMedicamento INTEGER NOT NULL REFERENCES HorarioMedicamento (Id),
                Data                 TEXT NOT NULL
            )
            """
        )
        db.execSQL("CREATE INDEX IX_Horario_Medicamento ON HorarioMedicamento (IdMedicamento)")
        db.execSQL("CREATE INDEX IX_Ingestao_Horario ON Ingestao (IdHorarioMedicamento)")
        db.execSQL("CREATE INDEX IX_Ingestao_Data ON Ingestao (Data)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // SQLite não altera NOT NULL: recria a tabela mantendo os Ids (as ingestões apontam para eles)
            db.execSQL(
                """
                CREATE TABLE HorarioMedicamento_novo (
                    Id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    IdMedicamento INTEGER NOT NULL REFERENCES Medicamento (Id),
                    Horario       TEXT NULL,
                    Quantidade    INTEGER NULL
                )
                """
            )
            db.execSQL(
                "INSERT INTO HorarioMedicamento_novo (Id, IdMedicamento, Horario, Quantidade) " +
                    "SELECT Id, IdMedicamento, Horario, Quantidade FROM HorarioMedicamento"
            )
            db.execSQL("DROP TABLE HorarioMedicamento")
            db.execSQL("ALTER TABLE HorarioMedicamento_novo RENAME TO HorarioMedicamento")
            db.execSQL("CREATE INDEX IX_Horario_Medicamento ON HorarioMedicamento (IdMedicamento)")
        }
    }
}
