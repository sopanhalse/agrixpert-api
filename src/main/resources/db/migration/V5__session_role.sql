-- One number can be a farmer, an expert or both (spec section 2). Each sign-in acts in one role.
-- Being registered in a role means having a farmers or experts row, so a wrong choice at sign-in
-- leaves nothing behind. Null for admins and for sign-ins from app versions that choose the role
-- after login (POST /me/role); those use users.role.
alter table user_sessions add column role varchar(16) check (role in ('FARMER', 'EXPERT'));
