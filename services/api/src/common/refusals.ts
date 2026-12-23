import {
  BadRequestException,
  ConflictException,
  HttpStatus,
  NotFoundException,
} from '@nestjs/common';

/** Why an entry cannot be saved the way it was sent. */
export type RefusalReason = 'CHANGED' | 'DELETED' | 'SAME_DATE' | 'OVERLAP' | 'FUTURE_DATE';

interface Refusal {
  reason: RefusalReason;
  message: string;
  /** With it, a device can send its own version again as the successor of this one. */
  currentVersion?: number;
}

/**
 * The answers Nest would give, with the reason added. The apps explain it in the
 * language of the person. The message is for logs and other clients.
 */
export const refused = {
  conflict: (refusal: Refusal) =>
    new ConflictException({ statusCode: HttpStatus.CONFLICT, error: 'Conflict', ...refusal }),
  notFound: (refusal: Refusal) =>
    new NotFoundException({ statusCode: HttpStatus.NOT_FOUND, error: 'Not Found', ...refusal }),
  badRequest: (refusal: Refusal) =>
    new BadRequestException({ statusCode: HttpStatus.BAD_REQUEST, error: 'Bad Request', ...refusal }),
};
