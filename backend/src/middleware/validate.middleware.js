const AppError = require('../utils/AppError');

/**
 * Validates request parts against zod schemas: validate({ body, params, query }).
 * Parsed (coerced/stripped) values are stored on req.validated; req.body is replaced too.
 */
function validate(schemas) {
  return (req, res, next) => {
    req.validated = req.validated || {};
    for (const part of ['params', 'query', 'body']) {
      if (!schemas[part]) continue;
      const result = schemas[part].safeParse(req[part] ?? {});
      if (!result.success) {
        const message = result.error.issues
          .map((issue) => (issue.path.length ? `${issue.path.join('.')}: ${issue.message}` : issue.message))
          .join('; ');
        return next(AppError.badRequest(message));
      }
      req.validated[part] = result.data;
      if (part === 'body') req.body = result.data;
    }
    return next();
  };
}

module.exports = validate;
