import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { CheckInStatus } from '@prisma/client';
import { IsOptional, IsString, Length } from 'class-validator';

export class CreateCheckInDto {
  @ApiPropertyOptional({
    description: 'Omitted: the server asks how to help, in the recipient’s language.',
    maxLength: 240,
  })
  @IsOptional()
  @IsString()
  @Length(1, 240)
  prompt?: string;
}

export class RespondCheckInDto {
  @ApiProperty({ maxLength: 500 })
  @IsString()
  @Length(1, 500)
  response!: string;
}

export enum CheckInDirection {
  SENT = 'SENT',
  RECEIVED = 'RECEIVED',
}

export class CheckInDto {
  @ApiProperty({ format: 'uuid' })
  id!: string;

  @ApiProperty({ enum: CheckInDirection })
  direction!: CheckInDirection;

  @ApiProperty()
  prompt!: string;

  @ApiProperty({ type: String, nullable: true })
  response!: string | null;

  @ApiProperty({ enum: CheckInStatus })
  status!: CheckInStatus;

  @ApiProperty()
  createdAt!: Date;

  @ApiProperty()
  expiresAt!: Date;

  @ApiProperty({ type: Date, nullable: true })
  answeredAt!: Date | null;
}
