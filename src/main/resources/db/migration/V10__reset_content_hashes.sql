-- Reset existing content hashes due to Unicode-aware normalisation and inclusion of servingSize and totalSugar
UPDATE products SET content_hash = NULL;
