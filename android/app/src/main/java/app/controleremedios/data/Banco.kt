package app.controleremedios.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Mesmo modelo do db/schema.sql da versão web. Horário é gravado como "HH:mm:ss", data como
 * "yyyy-MM-ddTHH:mm:ss" e dosagem como texto decimal ("50.00"), para não perder precisão.
 */
class Banco(context: Context) : SQLiteOpenHelper(context, "remedios.db", null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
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
                Horario       TEXT NOT NULL,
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
        // Versão 1: nada a migrar ainda
    }
}
