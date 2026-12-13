-- Migrazione V2: corregge le coordinate della fermata Salerno - P.zza della Concordia
-- (precedentemente posizionate in mare) verso gli stalli bus reali su Piazza della Concordia.
UPDATE bus_stops
SET latitude = 40.6738,
    longitude = 14.7705
WHERE id = 'SA_CONC';
