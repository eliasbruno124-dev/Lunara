import { Module } from '@nestjs/common';
import { EncryptionService } from '../common/security/encryption.service.js';
import { CheckInsController } from './check-ins.controller.js';
import { CheckInsService } from './check-ins.service.js';

@Module({
  controllers: [CheckInsController],
  providers: [CheckInsService, EncryptionService],
})
export class CheckInsModule {}
