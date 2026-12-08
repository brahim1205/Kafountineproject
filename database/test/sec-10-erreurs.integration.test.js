// SEC-10 : une erreur du client reçoit son code et un message clair, jamais une erreur interne (500).
const { describeIntegration, login, anonymous, origin } = require('./helpers/session');

describeIntegration('SEC-10 codes d\'erreur', () => {
  it('JSON invalide : 400', async () => {
    const agent = await login('agent@kafountine.gouv.sn');
    const res = await agent.post('/transactions').set('Content-Type', 'application/json').send('{"montant": ');
    expect(res.status).toBe(400);
    expect(res.body.message).toBe('Corps de requête JSON invalide.');
    expect(res.body.requestId).toBeTruthy();
  });

  it('méthode non permise : 405 ; route inconnue : 404', async () => {
    const agent = await login('agent@kafountine.gouv.sn');
    expect((await agent.delete('/auth/me')).status).toBe(405);
    expect((await agent.get('/route-qui-n-existe-pas')).status).toBe(404);
  });

  it('paramètres de notifications invalides : 400', async () => {
    const agent = await login('agent@kafountine.gouv.sn');
    expect((await agent.get('/notifications?limit=abc')).status).toBe(400);
    expect((await agent.get('/notifications?year=abc')).status).toBe(400);
    expect((await agent.get('/notifications?limit=10')).status).toBe(200);
  });

  it('fichier absent : 404', async () => {
    const agent = await login('agent@kafountine.gouv.sn');
    expect((await agent.session.get('/uploads/absent-0000.jpg')).status).toBe(404);
  });

  it('une route inconnue reste fermée sans connexion', async () => {
    expect((await anonymous().get('/api/v1/route-qui-n-existe-pas').set('Origin', origin)).status).toBe(404);
  });
});
