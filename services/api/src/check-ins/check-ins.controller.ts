import {
  Body,
  Controller,
  Get,
  HttpCode,
  Param,
  ParseUUIDPipe,
  Post,
} from '@nestjs/common';
import {
  ApiBearerAuth,
  ApiCreatedResponse,
  ApiNoContentResponse,
  ApiOkResponse,
  ApiTags,
} from '@nestjs/swagger';
import { UserRole } from '@prisma/client';
import { CurrentUser } from '../common/decorators/current-user.decorator.js';
import { Roles } from '../common/decorators/roles.decorator.js';
import { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { CheckInDto, CreateCheckInDto, RespondCheckInDto } from './check-ins.dto.js';
import { CheckInsService } from './check-ins.service.js';

@ApiTags('check-ins')
@ApiBearerAuth()
@Controller('api/v1/check-ins')
export class CheckInsController {
  constructor(private readonly checkIns: CheckInsService) {}

  @Get()
  @ApiOkResponse({ type: CheckInDto, isArray: true })
  list(@CurrentUser() user: AuthenticatedUser): Promise<CheckInDto[]> {
    return this.checkIns.list(user);
  }

  @Roles(UserRole.PARTNER)
  @Post()
  @ApiCreatedResponse({ type: CheckInDto })
  create(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: CreateCheckInDto,
  ): Promise<CheckInDto> {
    return this.checkIns.create(user, dto.prompt);
  }

  @Roles(UserRole.TRACKER)
  @Post(':id/respond')
  @ApiCreatedResponse({ type: CheckInDto })
  respond(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: RespondCheckInDto,
  ): Promise<CheckInDto> {
    return this.checkIns.respond(user, id, dto.response);
  }

  @Roles(UserRole.TRACKER)
  @Post(':id/dismiss')
  @HttpCode(204)
  @ApiNoContentResponse()
  dismiss(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id', ParseUUIDPipe) id: string,
  ): Promise<void> {
    return this.checkIns.dismiss(user, id);
  }
}
