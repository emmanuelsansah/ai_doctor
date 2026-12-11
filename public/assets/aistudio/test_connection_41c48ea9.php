<?php
declare(strict_types=1);

require_once __DIR__ . '/config/database.php';

$configPath = __DIR__ . '/config/app.php';
if (!is_file($configPath)) {
    http_response_code(500);
    exit('Database configuration not found.');
}

$config = require $configPath;

try {
    ai_doctor_database($config);
    echo 'Database connection successful.';
} catch (PDOException $exception) {
    error_log('Database connection test failed: ' . $exception->getMessage());
    http_response_code(500);
    echo 'Database connection failed. Check the database settings in config/app.php.';
}
