INSERT INTO rbac_permission (id, resource, action, scope, value, description)
VALUES
    (uuidv7(), 'workspace.member.admin', 'remove', 'workspace', 'workspace:member:admin:remove', 'Remove workspace owners and admins')
ON CONFLICT (value) DO NOTHING;
