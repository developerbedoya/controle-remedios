create table Medicamento
(
    Id                int auto_increment
        primary key,
    Nome              varchar(200) collate utf8mb3_uca1400_ai_ci not null,
    DosagemMiligramas decimal(8, 2)                              not null
);

create table HorarioMedicamento
(
    Id            int auto_increment
        primary key,
    IdMedicamento int  not null,
    Horario       time null, -- NULL = sem horário definido (tomar quando necessário)
    Quantidade    int  null,
    constraint HorarioMedicamento_Medicamento_Id_fk
        foreign key (IdMedicamento) references Medicamento (Id)
);

create table Ingestao
(
    Id                   int auto_increment
        primary key,
    IdHorarioMedicamento int      not null,
    Data                 datetime not null,
    constraint Ingestao_HorarioMedicamento_Id_fk
        foreign key (IdHorarioMedicamento) references HorarioMedicamento (Id)
);
