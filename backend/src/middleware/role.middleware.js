const AppError = require('../utils/AppError');

/** Allows the request only if req.user.role is one of `roles`. Use after authenticate. */
function requireRole(...roles) {
  return (req, res, next) => {
    if (!req.user) return next(AppError.unauthorized());
    if (!roles.includes(req.user.role)) return next(AppError.forbidden());
    return next();
  };
}

/** Blocks volunteers whose account has not been approved by an admin yet. */
function requireApprovedVolunteer(req, res, next) {
  if (!req.user) return next(AppError.unauthorized());
  if (req.user.role === 'volunteer' && !req.user.is_approved) {
    return next(AppError.forbidden('Volunteer account is pending admin approval', 'VOLUNTEER_NOT_APPROVED'));
  }
  return next();
}

/** Responder endpoints: approved volunteers and admins only. */
const requireResponder = [requireRole('volunteer', 'admin'), requireApprovedVolunteer];

module.exports = { requireRole, requireApprovedVolunteer, requireResponder };
