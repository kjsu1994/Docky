package community.comment.mapper;

import community.board.entity.Board;
import community.comment.dto.CommentDto;
import community.comment.entity.Comment;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CommentMapper {
    @Mapping(target = "likeCount", ignore = true)
    @Mapping(target = "creatorLevel", ignore = true)
    @Mapping(target = "hiddenYn", ignore = true)
    @Mapping(target = "moderatedBy", ignore = true)
    @Mapping(target = "moderatedAt", ignore = true)
    @Mapping(target = "moderateReason", ignore = true)
    @Mapping(target = "member", ignore = true)
    @Mapping(target = "board", ignore = true)
    Comment commentPostDtoToComment(CommentDto.Post commentPostDto);

    @Mapping(target = "likeCount", ignore = true)
    @Mapping(target = "creatorLevel", ignore = true)
    @Mapping(target = "hiddenYn", ignore = true)
    @Mapping(target = "moderatedBy", ignore = true)
    @Mapping(target = "moderatedAt", ignore = true)
    @Mapping(target = "moderateReason", ignore = true)
    @Mapping(target = "member", ignore = true)
    @Mapping(target = "board", ignore = true)
    Comment commentPatchDtoToComment(CommentDto.Patch commentPatchDto);

    @Mapping(source = "member.memberId", target = "memberId")
    @Mapping(source = "member", target = "member", qualifiedByName = "commentMemberResponse")
    CommentDto.Response commentToCommentResponse(Comment comment);

    //@Mapping(source = "board", target = "boardId", qualifiedByName = "boardId")
    @Mapping(source = "member", target = "member", qualifiedByName = "commentMemberResponse")
    CommentDto.InfoResponse commentToCommentInfoResponse(Comment comment);

    @Named("boardId")
    default long boardId(Board board) {return board.getBoardId();}

    @Named("commentMemberResponse")
    default MemberDto.Response commentMemberResponse(Member member) {
        if (member == null) {
            return null;
        }
        return new MemberDto.Response(
                member.getMemberId(),
                member.getEmail(),
                member.getName(),
                member.getPhone(),
                member.getAddress(),
                String.valueOf(member.getPoint()),
                member.getProfileUrl(),
                member.getMemberStatus(),
                member.getAuthProvider(),
                null,
                member.isPasswordResetRequired(),
                member.getTemporaryPasswordExpiresAt()
        );
    }

    List<CommentDto.InfoResponse> commentToCommentResponses(List<Comment> comments);
}
