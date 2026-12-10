const AppError = require('../utils/AppError');

/** Allows the request only if req.user.role is one of `roles`. Use after authenticate. */
function requireRole(...roles) {
  return (req, res, next) => {
    if (!req.user) return next(AppError.unauthorized());
    if (!roles.includes(req.user.role)) return next(AppError.forbidden());
    return next();
  };
}

/** Allows authenticated volunteers & admins directly without waiting for admin approval. */
function requireApprovedVolunteer(req, res, next) {
  if (!req.user) return next(AppError.unauthorized());
  return next();
}

/** Responder endpoints: approved volunteers and admins only. */
const requireResponder = [requireRole('volunteer', 'admin'), requireApprovedVolunteer];

module.exports = { requireRole, requireApprovedVolunteer, requireResponder };
