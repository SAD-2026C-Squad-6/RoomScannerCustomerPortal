-- Immutable vocabulary from External §6. The seed loader owns customer examples.
INSERT INTO rating_category VALUES ('SERVICE','Service'),('FRIENDLINESS','Friendliness'),('ROOM','Room');
INSERT INTO feedback_option(category_code,star_group,slot,option_code,label) VALUES
    ('SERVICE','LOW',1,'SERVICE_LOW_1','Service was slow'),
    ('SERVICE','LOW',2,'SERVICE_LOW_2','Services were unreliable'),
    ('SERVICE','MID',1,'SERVICE_MID_1','Service was adequate'),
    ('SERVICE','MID',2,'SERVICE_MID_2','Service could be more consistent'),
    ('SERVICE','HIGH',1,'SERVICE_HIGH_1','The food is delicious'),
    ('SERVICE','HIGH',2,'SERVICE_HIGH_2','The services are highly convenient and efficient'),
    ('FRIENDLINESS','LOW',1,'FRIENDLINESS_LOW_1','Staff were unwelcoming'),
    ('FRIENDLINESS','LOW',2,'FRIENDLINESS_LOW_2','Staff were unhelpful'),
    ('FRIENDLINESS','MID',1,'FRIENDLINESS_MID_1','Staff were polite'),
    ('FRIENDLINESS','MID',2,'FRIENDLINESS_MID_2','Help was available when requested'),
    ('FRIENDLINESS','HIGH',1,'FRIENDLINESS_HIGH_1','Staff were welcoming'),
    ('FRIENDLINESS','HIGH',2,'FRIENDLINESS_HIGH_2','Staff went out of their way to help'),
    ('ROOM','LOW',1,'ROOM_LOW_1','Room cleanliness needs improvement'),
    ('ROOM','LOW',2,'ROOM_LOW_2','Room facilities were poorly maintained'),
    ('ROOM','MID',1,'ROOM_MID_1','Room met basic needs'),
    ('ROOM','MID',2,'ROOM_MID_2','Room comfort was adequate'),
    ('ROOM','HIGH',1,'ROOM_HIGH_1','Room was clean and comfortable'),
    ('ROOM','HIGH',2,'ROOM_HIGH_2','Room facilities were well maintained');
