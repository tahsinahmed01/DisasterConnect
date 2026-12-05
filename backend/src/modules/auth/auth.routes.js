const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { registerBody, loginBody, refreshBody } = require('./auth.schemas');
const authService = require('./auth.service');

const router = Router();

router.post('/register', validate({ body: registerBody }), async (req, res) => {
  const user = await authService.register(req.body);
  res.status(201).json({ user });
});

router.post('/login', validate({ body: loginBody }), async (req, res) => {
  res.json(await authService.login(req.body));
});

router.post('/refresh', validate({ body: refreshBody }), async (req, res) => {
  res.json(await authService.refresh(req.body.refresh_token));
});

router.post('/logout', validate({ body: refreshBody }), async (req, res) => {
  await authService.logout(req.body.refresh_token);
  res.status(204).end();
});

module.exports = router;
