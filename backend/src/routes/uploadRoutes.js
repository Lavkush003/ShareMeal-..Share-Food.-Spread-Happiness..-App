'use strict';

const express = require('express');

const uploadController = require('../controllers/uploadController');
const { authenticate } = require('../middleware/auth');
const { upload } = require('../middleware/upload');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.use(authenticate);

router.post('/image', upload.single('image'), asyncHandler(uploadController.uploadImage));

router.get('/:storageKey', asyncHandler(uploadController.getSignedUrl));

module.exports = router;
